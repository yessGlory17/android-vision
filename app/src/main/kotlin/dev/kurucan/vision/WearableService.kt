package dev.kurucan.vision

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

object WearableSession {
    @Volatile var active = false
    @Volatile var status = ""
    @Volatile var answer = ""
    @Volatile var route = ""
    @Volatile var metrics = ""
}

/** One explicitly initiated foreground session. No persistent hotword or boot receiver. */
class WearableService : Service() {
    companion object {
        const val START = "com.cosmonex.cosmodex.WEARABLE_START"
        const val STOP = "com.cosmonex.cosmodex.WEARABLE_STOP"
        const val PREFER_BT = "prefer_bluetooth"
        const val MULTI = "multi_turn"
        const val TURNS = "turn_count"
        const val CONTEXT = "session_context"
        const val WAKE = "wake_template"
        const val SENSITIVITY = "wake_sensitivity"
        private const val CHANNEL = "wearable_voice"
        private const val ID = 82
    }
    private val main = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private var recognizer: SpeechRecognizer? = null
    private var speaker: AssistantSpeech? = null
    private var session = false
    private var finished = false
    private var deadline = 0L
    private var turns = 0
    private var maxTurns = 1
    private var memory = ConversationBuffer(false)
    private var sessionStart = 0L
    private var listenStart = 0L
    private var speechEnd = 0L
    private var readyMs: Long? = null
    private var resultMs: Long? = null
    private var apiMs: Long? = null
    private var batteryStart: Int? = null
    private var thermalRegistered = false
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val thermalListener = PowerManager.OnThermalStatusChangedListener { status ->
        if (!finished && session) {
            updateMetrics()
            if (status >= PowerManager.THERMAL_STATUS_SEVERE) end("Sessão encerrada por temperatura elevada")
        }
    }
    private var route: WearableAudioRoute? = null
    private var preferBluetooth = false
    private var wakeTemplates: List<Array<FloatArray>> = emptyList()
    private var wakeRequested = false
    private var wakeSensitivity = 1
    private var wakeStats: WakeCapture.Stats? = null
    private var wakeCapture: WakeCapture? = null
    private var cue: android.media.ToneGenerator? = null
    private var job: java.util.concurrent.Future<*>? = null
    private val overallTimeout = Runnable { end("Sessão encerrada por tempo limite") }
    private val listenTimeout = Runnable { end("Nenhum comando recebido. Inicie outra sessão.") }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { end("Sessão encerrada"); return START_NOT_STICKY }
        if (intent?.action != START || finished) { stopSelf(); return START_NOT_STICKY }
        if (session) return START_NOT_STICKY
        val manager = getSystemService(NotificationManager::class.java)
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ||
            !manager.areNotificationsEnabled()) {
            WearableSession.status = "Microfone e notificações precisam estar autorizados"
            stopSelf(); return START_NOT_STICKY
        }
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Sessões de voz Link", NotificationManager.IMPORTANCE_LOW))
        if (manager.getNotificationChannel(CHANNEL).importance == NotificationManager.IMPORTANCE_NONE) {
            WearableSession.status = "Ative o canal Sessões de voz Link nas notificações"
            stopSelf(); return START_NOT_STICKY
        }
        try {
            startForeground(ID, notification("Preparando sessão de voz"), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } catch (_: Exception) {
            WearableSession.status = "Inicie o modo vestível com a tela aberta"
            stopSelf(); return START_NOT_STICKY
        }
        session = true
        WearableSession.active = true
        WearableSession.answer = ""
        preferBluetooth = intent.getBooleanExtra(PREFER_BT, false)
        wakeRequested = intent.getBooleanExtra(WAKE, false)
        wakeSensitivity = intent.getIntExtra(SENSITIVITY, 1).coerceIn(0, 2)
        if (wakeRequested) {
            wakeTemplates = WakeProfile.load(this)
            if (wakeTemplates.size != 3) { end("Cadastre a frase Ei, Link antes de iniciar"); return START_NOT_STICKY }
        }
        maxTurns = WearablePolicy.validTurns(intent.getIntExtra(TURNS, if (intent.getBooleanExtra(MULTI, false)) 3 else 1))
        memory = ConversationBuffer(intent.getBooleanExtra(CONTEXT, false))
        sessionStart = SystemClock.elapsedRealtime()
        batteryStart = battery()
        WearableSession.metrics = ""
        updateMetrics()
        if (power.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) {
            end("Celular quente. Aguarde o resfriamento."); return START_NOT_STICKY
        }
        thermalRegistered = runCatching { power.addThermalStatusListener(mainExecutor, thermalListener); true }.getOrDefault(false)
        val duration = WearablePolicy.duration(maxTurns)
        deadline = SystemClock.elapsedRealtime() + duration
        main.postDelayed(overallTimeout, duration)
        WearableSession.route = "Rota automática do Android"
        speaker = AssistantSpeech(this, preferBluetooth) { message -> if (!finished) publish(message) }
        if (preferBluetooth) {
            publish("Preparando rota Bluetooth")
            route = WearableAudioRoute(this, main) { end("Rota Bluetooth interrompida. Inicie outra sessão.") }
            val requested = route?.request() == true
            if (!requested) { end("Rota Bluetooth indisponível. Confira os fones ou use rota automática."); return START_NOT_STICKY }
            val routeUntil = SystemClock.elapsedRealtime() + 5000L
            fun awaitRoute() {
                if (finished) return
                if (route?.confirmed() == true) {
                    WearableSession.route = "Rota de comunicação Bluetooth selecionada"
                    beginFirstInput()
                } else if (SystemClock.elapsedRealtime() >= routeUntil) end("Bluetooth não confirmou a rota")
                else main.postDelayed({ awaitRoute() }, 200L)
            }
            awaitRoute()
        } else beginFirstInput()
        return START_NOT_STICKY
    }

    private fun notification(message: String): Notification {
        val open = PendingIntent.getActivity(this, 1, Intent(this, WearableActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 2, Intent(this, WearableService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("Cosmodex · Link")
            .setContentText(message).setOngoing(true).setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(open)
            .addAction(Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel), "Parar", stop).build())
            .build()
    }
    private fun publish(message: String, notificationMessage: String = message) {
        WearableSession.status = message
        if (session && !finished) getSystemService(NotificationManager::class.java).notify(ID, notification(notificationMessage))
    }
    private fun battery(): Int? = getSystemService(BatteryManager::class.java)
        .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 }

    private fun updateMetrics() {
        if (sessionStart == 0L) return
        val seconds = (SystemClock.elapsedRealtime() - sessionStart) / 1000L
        val batteryNow = battery()
        val therm = when (power.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "normal"
            PowerManager.THERMAL_STATUS_LIGHT -> "leve"
            PowerManager.THERMAL_STATUS_MODERATE -> "moderado"
            else -> "elevado"
        }
        val lines = mutableListOf("Diagnóstico · $turns/$maxTurns interações · ${seconds}s", "Estado térmico Android: $therm")
        if (batteryStart != null && batteryNow != null) lines.add("Bateria: $batteryStart% → $batteryNow% (indicador aproximado)")
        readyMs?.let { lines.add("Microfone pronto: ${it}ms") }
        resultMs?.let { lines.add("Fim da fala → resultado: ${it}ms") }
        apiMs?.let { lines.add("Última consulta IA: ${it}ms") }
        wakeStats?.let { lines.add("Detector: ${it.candidates} candidatos · ${it.rejected} rejeitados · ${it.elapsedMs / 1000}s") }
        WearableSession.metrics = lines.joinToString("\n")
    }

    private fun releaseMic() {
        main.removeCallbacks(listenTimeout)
        val current = recognizer
        recognizer = null
        current?.let { runCatching { it.cancel() }; runCatching { it.destroy() } }
    }
    private fun beginFirstInput() {
        if (!wakeRequested) { beginRecognition(); return }
        if (finished) return
        val wait = WakeCalibration.waitMs(deadline - SystemClock.elapsedRealtime())
        if (wait < 1000L) { end("Tempo insuficiente para ativação"); return }
        publish("Microfone ativo · aguardando Ei, Link")
        val capture = WakeCapture(main)
        wakeCapture = capture
        capture.start(wait, wakeTemplates, wakeSensitivity) { match, message ->
            if (finished || wakeCapture !== capture) return@start
            wakeCapture = null
            wakeStats = capture.stats
            updateMetrics()
            wakeTemplates = emptyList()
            if (match == null) { end(message); return@start }
            publish("Link ativado · aguarde o sinal")
            cue = runCatching {
                android.media.ToneGenerator(if (preferBluetooth) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC, 55)
                    .apply { startTone(android.media.ToneGenerator.TONE_PROP_ACK, 180) }
            }.getOrNull()
            main.postDelayed({
                cue?.release(); cue = null
                if (!finished) beginRecognition()
            }, 400L)
        }
    }

    private fun beginRecognition() {
        if (finished || SystemClock.elapsedRealtime() >= deadline) { end("Sessão encerrada por tempo limite"); return }
        if (preferBluetooth && route?.confirmed() != true) { end("Rota Bluetooth indisponível"); return }
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) { end("Reconhecimento local indisponível"); return }
        try {
            listenStart = SystemClock.elapsedRealtime()
            speechEnd = 0L
            readyMs = null
            resultMs = null
            val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            recognizer = r
            r.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { if (recognizer === r) { readyMs = SystemClock.elapsedRealtime() - listenStart; updateMetrics(); publish("Microfone ativo · interação ${turns + 1}/$maxTurns") } }
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() { if (recognizer === r) speechEnd = SystemClock.elapsedRealtime() }
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
                override fun onError(error: Int) { if (recognizer === r) end("Voz indisponível ou não reconhecida ($error)") }
                override fun onResults(results: Bundle?) {
                    if (recognizer !== r) return
                    val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (speechEnd != 0L) resultMs = SystemClock.elapsedRealtime() - speechEnd
                    releaseMic()
                    if (phrase.isNullOrBlank()) end("Nenhum comando recebido") else { turns++; updateMetrics(); handle(phrase) }
                }
            })
            publish("Iniciando microfone")
            r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1))
            main.postDelayed(listenTimeout, 15_000L)
        } catch (_: Exception) { end("Não foi possível iniciar o reconhecimento local") }
    }

    private fun handle(phrase: String) {
        val q = AssistantQuestion.extract(phrase)
        if (q != null) {
            if (q.isBlank()) { respond("Diga: pergunte à IA, seguido da pergunta."); return }
            val config = AssistantClient.config(this)
            if (config == null) { respond("IA desativada. Configure o servidor na tela inicial."); return }
            publish("Consultando IA · microfone desligado")
            val history = memory.snapshot()
            val startedAt = SystemClock.elapsedRealtime()
            job = executor.submit {
                val reply = AssistantClient.askResult(config, q, history)
                val elapsed = SystemClock.elapsedRealtime() - startedAt
                main.post {
                    if (!finished) {
                        apiMs = elapsed
                        if (reply.success) memory.remember(q, reply.text)
                        updateMetrics()
                        respond(reply.text)
                    }
                }
            }
            return
        }
        val locale = Locale.forLanguageTag("pt-BR")
        when (WearableCommand.parse(phrase)) {
            WearableCommand.Kind.TIME -> respond("Agora são " + DateFormat.getTimeInstance(DateFormat.SHORT, locale).format(Date()))
            WearableCommand.Kind.DATE -> respond(DateFormat.getDateInstance(DateFormat.FULL, locale).format(Date()))
            WearableCommand.Kind.BATTERY -> {
                val pct = getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                respond(if (pct in 0..100) "Bateria em $pct por cento." else "Bateria indisponível.")
            }
            WearableCommand.Kind.VOLUME -> {
                val audio = getSystemService(AudioManager::class.java)
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                respond("Volume em " + (100 * audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max) + " por cento.")
            }
            WearableCommand.Kind.HELP -> respond("Você pode perguntar as horas, a data, a bateria ou o volume. Para outras perguntas diga: pergunte à IA.")
            WearableCommand.Kind.STOP -> end("Sessão encerrada")
            WearableCommand.Kind.UNKNOWN -> respond("Comando não reconhecido no modo vestível.")
        }
    }

    private fun respond(answer: String) {
        if (finished) return
        if (SystemClock.elapsedRealtime() >= deadline) { end("Sessão encerrada por tempo limite"); return }
        WearableSession.answer = answer
        publish("Preparando resposta · microfone desligado")
        val readyUntil = minOf(deadline, SystemClock.elapsedRealtime() + 5000L)
        fun play() {
            if (finished) return
            val tts = speaker
            if (tts == null) { end("Resposta disponível na tela"); return }
            if (!tts.isReady && SystemClock.elapsedRealtime() < readyUntil) { main.postDelayed({ play() }, 250L); return }
            if (preferBluetooth && route?.confirmed() != true) { end("Rota Bluetooth indisponível"); return }
            publish("Reproduzindo resposta · microfone desligado")
            tts.speak(answer, Prefs(this).speechRate) {
                if (!finished) {
                    if (WearablePolicy.canContinue(turns, maxTurns, SystemClock.elapsedRealtime(), deadline)) {
                        publish("Preparando próxima interação · microfone desligado")
                        main.postDelayed({ if (!finished) beginRecognition() }, 900L)
                    } else end("Sessão concluída · resposta disponível")
                }
            }
        }
        play()
    }

    private fun end(message: String) {
        if (finished) return
        finished = true
        if (thermalRegistered) runCatching { power.removeThermalStatusListener(thermalListener) }
        thermalRegistered = false
        memory.clear()
        wakeCapture?.cancel(); wakeCapture = null
        wakeTemplates = emptyList()
        cue?.release(); cue = null
        updateMetrics()
        main.removeCallbacksAndMessages(null)
        releaseMic()
        job?.cancel(true)
        speaker?.close()
        speaker = null
        route?.close()
        route = null
        WearableSession.route = ""
        WearableSession.status = message
        WearableSession.active = false
        if (session) stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) { end("Sessão encerrada"); super.onTaskRemoved(rootIntent) }
    override fun onDestroy() {
        if (!finished && session) end("Sessão encerrada")
        else { route?.close(); speaker?.close(); releaseMic() }
        executor.shutdownNow()
        super.onDestroy()
    }
}
