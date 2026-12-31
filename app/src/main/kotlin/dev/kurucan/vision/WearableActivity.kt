package dev.kurucan.vision

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

/** Independent audio-only interface. No Shizuku, camera, sensors or renderer. */
class WearableActivity : ComponentActivity() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var state: TextView
    private lateinit var answer: TextView
    private lateinit var start: Button
    private lateinit var bluetooth: android.widget.CheckBox
    private lateinit var sessionMode: android.widget.Spinner
    private lateinit var memory: android.widget.CheckBox
    private lateinit var metrics: TextView
    private lateinit var route: TextView
    private lateinit var wake: android.widget.CheckBox
    private lateinit var enroll: Button
    private lateinit var erase: Button
    private lateinit var profile: TextView
    private lateinit var sensitivity: android.widget.Spinner
    private lateinit var calibration: TextView
    private lateinit var positive: Button
    private lateinit var negative: Button
    private lateinit var resetCalibration: Button
    private val calibrationResults = WakeCalibration.Results()
    private var cachedTemplates: List<Array<FloatArray>> = emptyList()
    private var training: WakeCapture? = null
    private var profileReady = false
    private val samples = mutableListOf<Array<FloatArray>>()
    private val tick = object : Runnable {
        override fun run() { renderState(); main.postDelayed(this, 350) }
    }
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (allowed()) state.text = "Permissões prontas. Toque em iniciar."
        else state.text = "Autorize microfone e notificações para iniciar uma sessão."
    }
    private fun allowed() =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED &&
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
        getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cachedTemplates = WakeProfile.load(this)
        profileReady = cachedTemplates.size == 3
        fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(30), dp(24), dp(30))
            setBackgroundColor(0xFF091421.toInt())
        }
        fun label(text: String, size: Float) = TextView(this).apply {
            this.text = text; textSize = size; setTextColor(Color.WHITE)
            setPadding(0, dp(8), 0, dp(8))
        }
        layout.addView(label("COSMODEX / WEARABLE", 13f))
        layout.addView(label("Link Assistant", 32f).apply { setTypeface(typeface, Typeface.BOLD) })
        layout.addView(label("Conecte seus fones Bluetooth nos ajustes do Android. Inicie uma sessão, fale seu comando e teste bloquear a tela. A rota de microfone depende do dispositivo.", 16f))
        bluetooth = android.widget.CheckBox(this).apply { text = "Solicitar áudio de comunicação Bluetooth"; setTextColor(Color.WHITE) }
        sessionMode = android.widget.Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(this@WearableActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Uma interação · 90 s", "Três interações · 3 min", "Cinco interações · 5 min"))
            contentDescription = "Duração máxima da sessão"
        }
        memory = android.widget.CheckBox(this).apply {
            text = "Usar contexto temporário nas perguntas à IA"; setTextColor(Color.WHITE)
        }
        metrics = label("Diagnóstico da sessão: aguardando", 14f)
        route = label("Rota de áudio: automática", 14f)
        layout.addView(bluetooth)
        wake = android.widget.CheckBox(this).apply { text = "Aguardar Ei, Link antes do primeiro comando"; setTextColor(Color.WHITE) }
        profile = label("Perfil de voz: não configurado", 14f)
        enroll = Button(this).apply { text = "Cadastrar exemplo de Ei, Link"; setOnClickListener { recordExample() } }
        erase = Button(this).apply { text = "Apagar perfil acústico"; setOnClickListener { training?.cancel(); training = null; samples.clear(); WakeProfile.clear(this@WearableActivity); profileReady = false; cachedTemplates = emptyList(); calibrationResults.clear(); calibration.text = calibrationResults.description(); profile.text = "Perfil de voz: não configurado"; renderState() } }
        layout.addView(wake)
        layout.addView(profile)
        layout.addView(enroll)
        layout.addView(erase)
        layout.addView(label("Sensibilidade do detector", 14f))
        sensitivity = android.widget.Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(this@WearableActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Rigorosa · menos disparos", "Equilibrada", "Sensível · mais tolerância"))
            setSelection(1)
            contentDescription = "Sensibilidade"
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                    calibrationResults.clear()
                    if (::calibration.isInitialized) calibration.text = calibrationResults.description()
                }
            }
        }
        layout.addView(sensitivity)
        calibration = label(calibrationResults.description(), 14f)
        positive = Button(this).apply { text = "Teste positivo · diga Ei, Link"; setOnClickListener { testWake(true) } }
        negative = Button(this).apply { text = "Teste negativo · diga outra frase"; setOnClickListener { testWake(false) } }
        resetCalibration = Button(this).apply { text = "Zerar testes de calibração"; setOnClickListener { calibrationResults.clear(); calibration.text = calibrationResults.description() } }
        layout.addView(positive)
        layout.addView(negative)
        layout.addView(resetCalibration)
        layout.addView(calibration)
        layout.addView(label("Faça pelo menos 20 testes positivos e 30 negativos por ambiente. Os resultados são manuais e não representam precisão geral. Teste com os mesmos fones usados no cadastro.", 13f))
        layout.addView(label("Cadastre três exemplos em local silencioso, dizendo somente Ei, Link após tocar no botão. São salvas características acústicas privadas, não gravações. Detector experimental, não autentica sua identidade. Use a mesma rota de áudio no cadastro e no uso.", 13f))
        layout.addView(label("Modo de sessão", 14f))
        layout.addView(sessionMode)
        layout.addView(memory)
        layout.addView(label("Opcional: até duas perguntas e respostas anteriores serão enviadas à IA junto à nova pergunta explícita. O contexto local é apagado ao encerrar.", 13f))
        layout.addView(route)
        state = label("Pronto para iniciar", 18f)
        answer = label("", 16f)
        layout.addView(state)
        start = Button(this).apply {
            text = "Iniciar sessão de voz"
            setOnClickListener {
                launchSession()
            }
        }
        layout.addView(start)
        layout.addView(Button(this).apply {
            text = "Encerrar sessão"
            setOnClickListener { stopService(Intent(this@WearableActivity, WearableService::class.java)) }
        })
        layout.addView(label("Experimente: Que horas são? Quanto tenho de bateria? Pergunte à IA: o que é Kotlin?", 15f))
        layout.addView(answer)
        layout.addView(metrics)
        layout.addView(label("O microfone desliga durante a resposta. Diga 'parar' para encerrar. Botão X ou L1 de um controle pode iniciar ou encerrar a sessão com este aplicativo visível.", 13f))
        setContentView(ScrollView(this).apply { isFillViewport = true; addView(layout) })
    }
    private fun recordExample() {
        if (WearableSession.active || training != null) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { permissions.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)); return }
        if (!hasWindowFocus()) return
        profile.text = "Ouvindo · diga Ei, Link agora"
        val capture = WakeCapture(main)
        training = capture
        capture.start(6000L, null) { feature, message ->
            if (training !== capture) return@start
            training = null
            if (feature == null) { profile.text = message; return@start }
            samples.add(feature)
            if (samples.size == 3) {
                val saved = WakeProfile.save(this, samples)
                if (saved) { profileReady = true; cachedTemplates = samples.toList(); calibrationResults.clear(); calibration.text = calibrationResults.description() }
                samples.clear()
                profile.text = if (saved) "Perfil cadastrado" else "Exemplos inconsistentes. Cadastre novamente."
            } else profile.text = "Exemplo ${samples.size}/3 cadastrado"
        }
    }
    private fun testWake(expected: Boolean) {
        if (WearableSession.active || training != null || !profileReady || !hasWindowFocus()) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permissions.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)); return
        }
        val templates = cachedTemplates
        val threshold = WakeFeatures.threshold(templates)?.let { WakeCalibration.limit(it, sensitivity.selectedItemPosition) } ?: return
        calibration.text = if (expected) "Ouvindo · diga Ei, Link" else "Ouvindo · diga uma frase diferente"
        val capture = WakeCapture(main)
        training = capture
        capture.start(6000L, null) { feature, message ->
            if (training !== capture) return@start
            training = null
            if (feature == null) { calibration.text = "$message · teste não contabilizado"; return@start }
            val score = WakeFeatures.score(feature, templates)
            val accepted = score <= threshold
            calibrationResults.add(expected, accepted)
            val outcome = when {
                expected && accepted -> "Acerto"
                expected -> "Frase não reconhecida"
                accepted -> "Falso disparo"
                else -> "Frase rejeitada corretamente"
            }
            calibration.text = "$outcome · distância " + (if (score.isFinite()) String.format(java.util.Locale.US, "%.2f", score) else "fora da duração") +
                " / limite " + String.format(java.util.Locale.US, "%.2f", threshold) + "\n" + calibrationResults.description()
        }
    }

    private fun launchSession() {
                if (WearableSession.active || training != null) return
                if (wake.isChecked && !profileReady) { profile.text = "Cadastre três exemplos antes de iniciar"; return }
                if (!allowed()) {
                    permissions.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS))
                } else if (hasWindowFocus()) {
                    runCatching { startForegroundService(Intent(this@WearableActivity, WearableService::class.java).setAction(WearableService.START)
                        .putExtra(WearableService.PREFER_BT, bluetooth.isChecked)
                        .putExtra(WearableService.TURNS, listOf(1, 3, 5)[sessionMode.selectedItemPosition.coerceIn(0, 2)])
                        .putExtra(WearableService.CONTEXT, memory.isChecked)
                        .putExtra(WearableService.WAKE, wake.isChecked)
                        .putExtra(WearableService.SENSITIVITY, sensitivity.selectedItemPosition)) }
                        .onFailure { state.text = "Não foi possível iniciar. Mantenha o aplicativo visível." }
                }
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.isFromSource(android.view.InputDevice.SOURCE_GAMEPAD) &&
            event.keyCode in listOf(android.view.KeyEvent.KEYCODE_BUTTON_X, android.view.KeyEvent.KEYCODE_BUTTON_L1)) {
            if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                if (WearableSession.active) stopService(Intent(this, WearableService::class.java)) else launchSession()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }
    private fun renderState() {
        if (WearableSession.status.isNotBlank()) state.text = WearableSession.status
        answer.text = WearableSession.answer
        val idle = !WearableSession.active && training == null
        start.isEnabled = idle
        wake.isEnabled = idle
        enroll.isEnabled = idle
        erase.isEnabled = idle
        sensitivity.isEnabled = idle
        positive.isEnabled = idle && profileReady
        negative.isEnabled = idle && profileReady
        resetCalibration.isEnabled = idle
        if (training == null) {
            val saved = profileReady
            enroll.text = "Cadastrar exemplo ${samples.size + 1}/3"
            if (saved && samples.isEmpty() && profile.text == "Perfil de voz: não configurado") profile.text = "Perfil de voz cadastrado"
            if (!saved && samples.isEmpty() && profile.text == "Perfil de voz cadastrado") profile.text = "Perfil de voz: não configurado"
        }
        bluetooth.isEnabled = !WearableSession.active
        sessionMode.isEnabled = !WearableSession.active
        memory.isEnabled = !WearableSession.active
        metrics.text = WearableSession.metrics.ifBlank { "Diagnóstico da sessão: aguardando" }
        route.text = if (WearableSession.active) WearableSession.route else "Rota: " + if (bluetooth.isChecked) "Bluetooth solicitado ao iniciar" else "automática do Android"
    }
    override fun onStart() { super.onStart(); main.post(tick) }
    override fun onPause() {
        if (training != null) { training?.cancel(); training = null; profile.text = "Captura interrompida. Toque para tentar novamente."; calibration.text = calibrationResults.description() }
        super.onPause()
    }
    override fun onStop() { main.removeCallbacks(tick); super.onStop() }
}
