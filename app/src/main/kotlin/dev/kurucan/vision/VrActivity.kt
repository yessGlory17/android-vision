package dev.kurucan.vision

import android.content.ComponentName
import android.content.Intent
import android.speech.SpeechRecognizer
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import androidx.activity.result.contract.ActivityResultContracts
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.tan

class VrActivity : ComponentActivity(), GLSurfaceView.Renderer, Scene.Host {
    private lateinit var view: GLSurfaceView
    private lateinit var prefs: Prefs
    private lateinit var head: HeadTracker
    private lateinit var thermal: ThermalGuard
    private lateinit var shell: ShellClient
    private lateinit var camera: CameraFeed
    private lateinit var audio: AudioManager
    private lateinit var room: Room
    private var roomOpened = false
    /** Peak rotation speed, decaying slowly; camera frames arrive late. */
    private var motion = 0f
    private val renderPolicy = RenderPolicy()
    private var activeRenderScale = 1.2f
    private var eyesDirty = true
    private var uploadedCameraSerial = -1L
    @Volatile private var mouseAttached = false
    private var statFrames = 0
    private var statWorst = 0f
    private var statSince = 0L
    /** Restart times when ARCore stalls; if it happens often, fall back to simple mode. */
    private val roomRestarts = ArrayDeque<Long>()
    /** There is one camera: CameraX must wait while room scanning is starting. */
    private var roomPending = false
    @Volatile private var started = false
    @Volatile private var resumedAt = 0L
    @Volatile private var scanWanted = true
    private val io = Executors.newSingleThreadScheduledExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val ambientSound=V9AmbientSound.Player()
    private val ambientTick=object:Runnable{override fun run(){if(!started)return;ambientSound.update(V9AmbientSound.mode(prefs.ambientSound,prefs.environment,prefs.beachRain,level.ordinal,recognizer!=null||wakeArmed||assistantJob?.isDone==false),prefs.ambientSoundVolume);main.postDelayed(this,1000L)}}
    private var recognizer: SpeechRecognizer? = null
    private lateinit var speaker: AssistantSpeech
    private var lastAnswer = ""
    private var speechEpoch = 0
    private val dialogue=V9ConversationSession()
    private var dialogueReply=false
    private var dialogueSpoke=false
    private var dialogueResume:Runnable?=null
    private fun endDialogue(){dialogue.stop();dialogueReply=false;dialogueSpoke=false;dialogueResume?.let{main.removeCallbacks(it)};dialogueResume=null}
    private fun dialogueSpeech(active:Boolean){
        if(!dialogueReply)return
        if(active){dialogueSpoke=true;return}
        if(!dialogueSpoke)return
        dialogueReply=false;dialogueSpoke=false
        dialogueResume=Runnable{
            dialogueResume=null
            if(started&&!isFinishing&&prefs.continuousDialogue&&level<ThermalGuard.Level.HOT&&recognizer==null&&!wakeArmed&&dialogue.next(SystemClock.uptimeMillis())){
                assistantVoice=true;beginVoice()
            }else endDialogue()
        }.also{main.postDelayed(it,650L)}
    }
    private var wakeArmed = false
    private var wakeUntil = 0L
    private var wakeExtended=false
    private var wakeAwaitingCommand=false
    private var wakeAttempts = 0
    private var wakeRestart: Runnable? = null
    private var wakeDeadline: Runnable? = null
    private var permissionForWake = false

    override fun toggleWake() = runOnUiThread {
        if (!started || isFinishing) return@runOnUiThread
        endDialogue()
        if (wakeArmed) { endWake("Ativação por voz desarmada"); return@runOnUiThread }
        if (level >= ThermalGuard.Level.HOT) { post { it.toast("Celular quente. Escuta indisponível") }; return@runOnUiThread }
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            permissionForWake = true
            voicePermission.launch(android.Manifest.permission.RECORD_AUDIO)
            return@runOnUiThread
        }
        speechEpoch++
        speaker.stop()
        stopVoice()
        wakeArmed = true
        wakeExtended=prefs.mascotExtendedWake
        wakeUntil = SystemClock.uptimeMillis() + WakePhrase.sessionMs(wakeExtended)
        wakeAttempts = 0
        wakeDeadline = Runnable { if (wakeArmed) endWake("Sessão de ativação encerrada") }.also {
            main.postDelayed(it, WakePhrase.sessionMs(wakeExtended))
        }
        nextWake()
    }

    private fun endWake(message: String = "") {
        wakeArmed = false
        wakeAwaitingCommand=false
        wakeRestart?.let { main.removeCallbacks(it) }
        wakeDeadline?.let { main.removeCallbacks(it) }
        wakeRestart = null
        wakeDeadline = null
        stopVoice()
        if (message.isNotEmpty() && started) post { it.toast(message) }
    }

    private fun nextWake() {
        if (!wakeArmed) return
        if (!started || isFinishing || level >= ThermalGuard.Level.HOT ||
            SystemClock.uptimeMillis() >= wakeUntil || wakeAttempts >= WakePhrase.maxAttempts(wakeExtended)) {
            endWake("Sessão de ativação encerrada"); return
        }
        wakeAttempts++
        beginVoice(true)
    }

    private fun retryWake() {
        if (!wakeArmed) return
        post { it.voiceIndicator("Ei, Minerva · aguardando", true) }
        wakeRestart?.let { main.removeCallbacks(it) }
        wakeRestart = Runnable { wakeRestart = null; nextWake() }.also { main.postDelayed(it, 1200) }
    }

    override fun mediaCommand(kind:VoiceCommand.Kind) = runOnUiThread {
        if(!started||isFinishing)return@runOnUiThread
        val key=when(kind){
            VoiceCommand.Kind.MEDIA_PLAY->KeyEvent.KEYCODE_MEDIA_PLAY
            VoiceCommand.Kind.MEDIA_PAUSE->KeyEvent.KEYCODE_MEDIA_PAUSE
            VoiceCommand.Kind.MEDIA_NEXT->KeyEvent.KEYCODE_MEDIA_NEXT
            VoiceCommand.Kind.MEDIA_PREVIOUS->KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else->return@runOnUiThread
        }
        val result=runCatching{
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN,key))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP,key))
        }
        post{it.toast(if(result.isSuccess)"Comando de mídia enviado" else "Controle de mídia indisponível")}
    }

    override fun commandFeedback(text:String) = runOnUiThread {
        if(!started||isFinishing)return@runOnUiThread
        post{it.toast(text)}
        if(prefs.speakAnswers&&level<ThermalGuard.Level.HOT&&recognizer==null&&!wakeArmed&&assistantJob?.isDone!=false)
            speaker.speakLocal(text,prefs.speechRate)
    }

    override fun companionComment(text:String) = runOnUiThread {
        if(!started||isFinishing||!prefs.mascotInitiative||recognizer!=null||wakeArmed||assistantJob?.isDone==false)return@runOnUiThread
        post{it.toast(text)}
        // Spontaneous comments use offline TTS only: no additional provider requests or credits.
        if(prefs.speakAnswers&&level==ThermalGuard.Level.COOL)speaker.speakLocal(text,prefs.speechRate)
    }

    override fun replayAssistant() = runOnUiThread {
        if (!started || isFinishing) return@runOnUiThread
        if (recognizer != null || wakeArmed) { post { it.toast("Encerre a escuta antes de reproduzir") }; return@runOnUiThread }
        if (lastAnswer.isBlank()) { post { it.toast("Nenhuma resposta para reproduzir") }; return@runOnUiThread }
        speaker.speak(lastAnswer, prefs.speechRate, if(prefs.fishSpeech)AssistantClient.config(this) else null)
    }

    override fun silenceAssistant() = runOnUiThread {
        endDialogue()
        speechEpoch++
        speaker.stop()
    }
    private val assistantExecutor = Executors.newSingleThreadExecutor()
    private var assistantJob: java.util.concurrent.Future<*>? = null
    private var assistantGeneration = 0
    private fun handlePhrase(phrase: String, askAssistant:Boolean=false) {
        if(askAssistant){
            if(VoiceCommand.normalize(phrase) in listOf("encerrar conversa","pare de ouvir","fim da conversa")){endDialogue();post{it.toast("Conversa encerrada")};return}
            val command=V9AgentTools.command(phrase)
            if(command!=null){endDialogue();post{it.voiceCommand(command)};return}
        }
        val question = if(askAssistant)phrase.trim() else AssistantQuestion.extract(phrase)
        if (question == null) { post { it.voiceCommand(phrase) }; return }
        if (question.isBlank()) { post { it.toast("Diga: pergunte à IA, seguido da pergunta") }; return }
        val config = AssistantClient.config(this)
        if (config == null) { post { it.showAssistant(question, "IA desativada. Configure o servidor na tela inicial.") }; return }
        if (assistantJob?.isDone == false) { post { it.toast("Já existe uma pergunta em andamento") }; return }
        val generation = ++assistantGeneration
        val answerSpeechEpoch = speechEpoch
        lastAnswer = ""
        post { world ->
            world.conversationThinking(true);world.showAssistant(question, "Consultando a IA…")
            val spatial=world.assistantSpatialContext()?.json()
            main.post {
                if(started&&generation==assistantGeneration)submitAssistant(config,question,generation,answerSpeechEpoch,spatial)
            }
        }
    }
    private fun submitAssistant(config:AssistantClient.Config,question:String,generation:Int,answerSpeechEpoch:Int,spatial:org.json.JSONObject?){
        assistantJob = assistantExecutor.submit {
            val answer = MinervaMemory(this).use { memory ->
                val response=AssistantClient.ask(config,question,memory.recent(),spatial)
                if(response.success)memory.record(question,response.text)
                response
            }
            main.post {
                if (started && generation == assistantGeneration) {
                    lastAnswer = if(answer.success)answer.text else ""
                    post { it.conversationThinking(false);if(answer.success)it.conversationExpression(answer.expression);it.showAssistant(question, answer.text, false) }
                    if (answer.success && prefs.speakAnswers && recognizer == null && !wakeArmed && speechEpoch == answerSpeechEpoch) {
                        dialogueReply=dialogue.active(SystemClock.uptimeMillis())&&prefs.continuousDialogue
                        dialogueSpoke=false
                        speaker.speak(answer.text, V9VoiceDelivery.rate(prefs.speechRate,answer.expression,prefs.mascotExpressiveVoice), if(prefs.fishSpeech)config else null)
                    }
                }
            }
        }
    }
    private var voiceTimeout: Runnable? = null
    private var assistantVoice=false
    private val voicePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val wasWake = permissionForWake
        permissionForWake = false
        if (granted && started) {
            if (wasWake) post { it.toast("Microfone autorizado. Selecione ativação novamente") }
            else beginVoice()
        } else if (started) post { it.toast("Microfone não autorizado") }
    }

    override fun requestVoice() = requestVoice(false)
    override fun requestAssistantVoice() = requestVoice(true)
    private fun requestVoice(askAssistant:Boolean) = runOnUiThread {
        if (!started || isFinishing) return@runOnUiThread
        val wasDialogue=dialogue.active(SystemClock.uptimeMillis())
        endDialogue()
        speechEpoch++
        speaker.stop()
        if(wasDialogue&&recognizer==null){post{it.toast("Conversa encerrada")};return@runOnUiThread}
        if (wakeArmed) { endWake("Ativação encerrada"); return@runOnUiThread }
        if (recognizer != null) {
            stopVoice()
            post { it.toast("Escuta encerrada") }
        } else if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            if(askAssistant&&prefs.continuousDialogue)dialogue.start(SystemClock.uptimeMillis())
            assistantVoice=askAssistant
            permissionForWake = false
            voicePermission.launch(android.Manifest.permission.RECORD_AUDIO)
        } else {if(askAssistant&&prefs.continuousDialogue)dialogue.start(SystemClock.uptimeMillis());assistantVoice=askAssistant;beginVoice()}
    }

    private fun stopVoice() {
        assistantVoice=false
        voiceTimeout?.let { main.removeCallbacks(it) }
        voiceTimeout = null
        val current = recognizer
        recognizer = null
        current?.let { runCatching { it.cancel() }; runCatching { it.destroy() } }
        if (::view.isInitialized) post { it.voiceIndicator(if (wakeArmed) "Ei, Minerva · aguardando" else "", wakeArmed) }
    }

    private fun beginVoice(wake: Boolean = false) {
        if (!started || recognizer != null || isFinishing) return
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
            if (wake) endWake()
            post { it.toast("Reconhecimento local indisponível neste celular") }
            return
        }
        try {
            val current = SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            recognizer = current
            current.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { if (recognizer === current) post { it.voiceIndicator(if (wake) "Ouvindo: Ei, Minerva" else "Microfone ativo", wake) } }
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
                override fun onError(error: Int) {
                    if (recognizer !== current) return
                    stopVoice()
                    if (wake && wakeArmed && error in listOf(SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) {wakeAwaitingCommand=false;retryWake()}
                    else if (wake) endWake("Ativação indisponível ($error)")
                    else if (started) {endDialogue();post { it.toast("Voz indisponível ou não reconhecida. Tente novamente ($error)") }}
                }
                override fun onResults(results: Bundle?) {
                    if (recognizer !== current) return
                    val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    val askAssistant=assistantVoice
                    stopVoice()
                    if (!started) return
                    if (wake) {
                        val addressed=WakePhrase.command(phrase.orEmpty())
                        val direct=if(wakeAwaitingCommand)addressed?:V9AgentTools.command(phrase.orEmpty()) else addressed
                        wakeAwaitingCommand=false
                        if(wakeArmed&&direct!=null){
                            if(wakeExtended){post{it.voiceCommand(direct)};retryWake()}
                            else{endWake();post{it.voiceCommand(direct)}}
                        }else if(wakeArmed&&WakePhrase.stops(phrase.orEmpty())){
                            endWake("Escuta encerrada")
                        }else if (wakeArmed && WakePhrase.matches(phrase.orEmpty())) {
                            if(wakeExtended){wakeAwaitingCommand=true;post{it.toast("Estou ouvindo. Diga seu comando")};retryWake()}
                            else{endWake();post { it.toast("Minerva ativada. Diga seu comando") };beginVoice()}
                        } else if (wakeArmed) retryWake()
                    } else if (phrase.isNullOrBlank()) {endDialogue();post { it.toast("Nenhum comando reconhecido") }}
                    else handlePhrase(phrase,askAssistant)
                }
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            current.startListening(intent)
            voiceTimeout = Runnable {
                if (recognizer === current) {
                    stopVoice()
                    if (wake && wakeArmed) {wakeAwaitingCommand=false;retryWake()}
                    else if (started) {endDialogue();post { it.toast("Tempo de escuta encerrado") }}
                }
            }.also { main.postDelayed(it, 12000) }
            post { it.voiceIndicator(if (wake) "Ei, Minerva · iniciando" else "Microfone ativo", wake) }
        } catch (_: Exception) {
            if (wake) endWake() else stopVoice()
            post { it.toast("Não foi possível iniciar a voz local") }
        }
    }

    @Volatile private var scene: Scene? = null
    @Volatile private var apps: List<AppEntry> = emptyList()
    @Volatile private var level = ThermalGuard.Level.COOL
    @Volatile private var stereo = true
    @Volatile private var rotation = Surface.ROTATION_90
    @Volatile private var lensDirty = true

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) = Unit
        override fun onDisplayRemoved(id: Int) = Unit
        override fun onDisplayChanged(id: Int) {
            val display = getSystemService(DisplayManager::class.java).getDisplay(id) ?: return
            if (id == this@VrActivity.display.displayId) {
                rotation = display.rotation
                camera.onRotation(display.rotation)
            }
            else if (display.rotation % 2 == 1) post { it.onDisplayRotated(id) }
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        prefs = Prefs(this)
        speaker = AssistantSpeech(this, { message -> if (started) post { it.toast(message) } }, { active -> if(started){post { it.conversationSpeech(active) };dialogueSpeech(active)} })
        stereo = prefs.stereo
        head = HeadTracker(this)
        audio = getSystemService(AudioManager::class.java)
        volumeControlStream = AudioManager.STREAM_MUSIC
        shell = ShellClient(this, onReady = { post { it.onShellReady() } }) {
            post {
                it.closeAll()
                it.toast("Lost connection to Shizuku")
            }
        }
        shell.bind()
        room = Room(this)
        // Fixed 60 Hz (lower frame rate rather than resolution: less heat), not lowered when hot. Only this window's preference; system settings are untouched.
        window.attributes = window.attributes.apply { preferredRefreshRate = 60f }
        thermal = ThermalGuard(this, ::onHeat)
        camera = CameraFeed(this, PinchDetector(pinchSink), { }, { m -> post { it.toast(m) } })

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        view = GLSurfaceView(this).apply {
            setEGLContextClientVersion(3)
            // RGBA and "recordable" so the demo video encoder can be fed with the same config (it rejects formats without alpha).
            setEGLConfigChooser(RecordableConfigChooser)
            preserveEGLContextOnPause = true
            setRenderer(this@VrActivity)
            isFocusableInTouchMode = true
            pointerIcon = android.view.PointerIcon.getSystemIcon(this@VrActivity, android.view.PointerIcon.TYPE_NULL)
            setOnCapturedPointerListener { _, event -> handleMouse(event, true) }
        }
        setContentView(view)
        view.requestFocus()
        getSystemService(android.hardware.input.InputManager::class.java).registerInputDeviceListener(mouseDevices, main)
        hideBars()
        rotation = display.rotation
        getSystemService(DisplayManager::class.java).registerDisplayListener(displayListener, main)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (scene == null) exit() else post { it.onBack() }
            }
        })
        io.execute {
            apps = AppRepository.load(this)
            post { it.setApps(apps) }
        }
        if (prefs.room && cameraAllowed()) {
            roomPending = true
            io.execute {
                val ok = room.open()
                runOnUiThread {
                    roomPending = false
                    roomOpened = ok
                    if (!ok) post { it.toast("Room scanning isn't available on this phone") }
                    applyCamera()
                }
            }
        }
        io.scheduleWithFixedDelay(::watchWindows, 1, 1, TimeUnit.SECONDS)
    }

    override fun onStart() {
        super.onStart()
        view.queueEvent { lastFrame = 0L; statSince = 0L; statFrames = 0; statWorst = 0f }
        resumedAt = SystemClock.uptimeMillis()
        started = true
        main.removeCallbacks(ambientTick);main.post(ambientTick)
        reportMousePresence()
        head.start()
        thermal.start()
        view.onResume()
        applyCamera()
        // Reattach app displays that were stopped while in the background.
        post { s -> s.openWindows().forEach { w -> if (w.displayId >= 0 && !w.closed) shell.call { it.setSurface(w.displayId, w.surface) } } }
    }

    override fun onPause() {
        mouseFrames.reset()
        if (view.hasPointerCapture()) view.releasePointerCapture()
        post { it.mouseOff(); it.cancelPress(); it.resetKeyboardInput(); it.clearClipboardSession() }
        endDialogue()
        if (wakeArmed) endWake()
        else stopVoice()
        super.onPause()
    }

    override fun onStop() {
        started = false
        main.removeCallbacks(ambientTick);ambientSound.stop()
        endWake()
        speechEpoch++
        speaker.stop()
        assistantGeneration++
        assistantJob?.cancel(true)
        assistantJob = null
        stopVoice()
        // Nothing runs in the background: sensors, camera, GPU and virtual displays stop.
        post { s -> s.openWindows().forEach { w -> if (w.displayId >= 0 && !w.closed) shell.call { it.setSurface(w.displayId, null) } } }
        view.queueEvent(::stopDemo) // finalize the file cleanly (before GL stops)
        camera.configure(passthrough = false, hands = false)
        head.stop()
        thermal.stop()
        view.onPause()
        started = false
        room.pause() // after GL has stopped
        super.onStop()
    }

    override fun onDestroy() {
        main.removeCallbacks(ambientTick);ambientSound.stop()
        endWake()
        speaker.close()
        assistantExecutor.shutdownNow()
        stopVoice()
        getSystemService(DisplayManager::class.java).unregisterDisplayListener(displayListener)
        getSystemService(android.hardware.input.InputManager::class.java).unregisterInputDeviceListener(mouseDevices)
        camera.close()
        io.shutdownNow()
        Thread { if (io.awaitTermination(5, TimeUnit.SECONDS)) room.close() }.start()
        // Killing the service process also closes all virtual displays.
        shell.unbind()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) { hideBars(); if (::view.isInitialized) reportMousePresence() }
        else if (::view.isInitialized) { mouseFrames.reset(); if (view.hasPointerCapture()) view.releasePointerCapture(); post { it.cancelMouseButtons(); it.cancelPress(); it.resetKeyboardInput() } }
    }

    private fun hideBars() = window.insetsController?.run {
        systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsets.Type.systemBars())
    }

    private fun post(block: (Scene) -> Unit): Unit = view.queueEvent { scene?.let(block) }

    // ---------------------------------------------------------------- heat and camera

    private fun onHeat(next: ThermalGuard.Level) {
        // Resolution is constrained by RenderPolicy; retain camera shutdown and critical exit.
        level = next
        when (next) {
            ThermalGuard.Level.HOT -> {
                if (wakeArmed) endWake("Ativação pausada por temperatura")
                post { it.toast("Temperatura alta: câmera pausada. Retire os óculos se o aparelho estiver quente.") }
                applyCamera()
            }
            ThermalGuard.Level.CRITICAL -> {
                Toast.makeText(this, "Minerva encerrada por proteção térmica. Retire o aparelho dos óculos e deixe esfriar.", Toast.LENGTH_LONG).show()
                finish()
            }
            else -> applyCamera()
        }
    }

    private fun cameraAllowed() =
        checkSelfPermission(android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED

    private fun applyCamera() {
        // onSurfaceCreated calls this again once the scene is ready.
        if (roomPending || !started || scene == null) return
        val allowed = level < ThermalGuard.Level.HOT && cameraAllowed()
        camera.economical = prefs.s24Profile
        val suspendHands = prefs.s24Profile && mouseAttached
        if (suspendHands && !camera.handsSuspended) camera.handsStopped()
        camera.handsSuspended = suspendHands
        if (roomOpened) {
            if (!allowed) {
                if (prefs.environment == Environment.CAMERA) post { it.cameraUnavailable("Câmera indisponível. Retorno à praia.") }
                // Pause ARCore on the GL thread while rendering continues.
                if (room.active) view.queueEvent {
                    room.pause()
                    scene?.environment?.dropRoom()
                    scene?.cameraUnavailable("Câmera pausada. Retorno à praia.")
                }
                camera.handsStopped()
                return
            }
            camera.configure(passthrough = false, hands = false)
            if (room.active || room.resume()) {
                if (!prefs.hands || suspendHands) camera.handsStopped()
                if (scanWanted) {
                    scanWanted = false
                    post { it.startScan() }
                }
                return
            }
            roomOpened = false
        }
        val passthrough = prefs.environment == Environment.CAMERA
        if (!allowed && (passthrough || prefs.hands) && level < ThermalGuard.Level.HOT)
            post { it.toast("No camera permission. You can grant it on the start screen") }
        if (!allowed && passthrough) post { it.cameraUnavailable("Câmera indisponível. Retorno à praia.") }
        else post { it.environment.select(prefs.environment) }
        camera.configure(allowed && passthrough, allowed && prefs.hands && !suspendHands)
    }

    private val pinchSink = object : PinchDetector.Sink {
        override fun onPinchDown() = post { it.handPress() }
        override fun onHand(tips: FloatArray, closeness: Float, depth: Float, palm: Float) = post { it.handAt(tips, closeness, depth, palm) }
        override fun onHandLost() = post { it.handGone() }
        override fun onPinchUp() = post { it.handRelease() }
        override fun onPinchCancel() = post { it.handCancel() }
    }

    // ---------------------------------------------------------------- Scene.Host (called from the GL thread)

    override fun openWindow(window: AppWindow) {
        val w = window.pixelW
        val h = window.pixelH
        io.execute {
            if (window.closed) return@execute
            val error = try {
                val service = shell.service ?: error("Shizuku is not connected")
                window.displayId = if (window.desktop) service.createDesktopDisplay(window.surface)
                    else service.createDisplay("Minerva: ${window.app.label}", w, h, window.density, window.surface)
                if (window.closed || window.desktop) null else if (window.chatWeb) service.launchChat(window.displayId,window.app.component.substringBefore('/'))
                else service.launch(window.displayId, window.app.component)
            } catch (e: Exception) {
                Log.e("Vision", "window", e)
                e.message ?: e.javaClass.simpleName
            }
            if (window.closed) releaseWindowDisplay(window)
            else if (error != null) {
                Log.e("Vision", "launch: $error")
                post {
                    it.close(window)
                    it.toast(if (window.desktop) "Desktop virtual recusado pela ROM. Janelas comuns continuam disponíveis." else "Não foi possível abrir ${window.app.label} em VR. Pressione o ícone por mais tempo para abrir no celular.")
                }
            } else {
                window.readyAt = SystemClock.uptimeMillis()
                window.launchReady = true
                if (window.desktop) window.desktopTasks = "Display criado; aguardando launcher"
                post {
                    if (!window.closed && window.displayId >= 0) {
                        if (window.pixelW != w || window.pixelH != h)
                            shell.call { service -> service.resizeDisplay(window.displayId, window.pixelW, window.pixelH, window.density) }
                        if (!started) shell.call { service -> service.setSurface(window.displayId, null) }
                    }
                }
            }
        }
    }

    override fun launchInDesktop(window: AppWindow, app: AppEntry) {
        io.execute {
            if (window.closed || !window.desktop || !window.launchReady || window.displayId < 0) return@execute
            val result = runCatching { val service = shell.service ?: error("Shizuku indisponível"); service.launch(window.displayId, app.component) }
            post { it.toast(if(result.isSuccess && result.getOrNull()==null) "Solicitação de abertura enviada ao desktop" else "Não foi possível iniciar o app no desktop") }
        }
    }

    override fun launchSearchIn(window:AppWindow,query:String){
        io.execute {
            if(window.closed||!window.launchReady||window.displayId<0)return@execute
            val result=runCatching{
                val service=shell.service?:error("Shizuku indisponível")
                service.launchSearch(window.displayId,window.app.component.substringBefore('/'),query)
            }
            post{it.toast(if(result.isSuccess&&result.getOrNull()==null)"Pesquisa solicitada ao navegador" else "Não foi possível iniciar a pesquisa")}
        }
    }

    override fun launchChatIn(window: AppWindow, app: AppEntry) {
        io.execute {
            if (window.closed || !window.launchReady || window.displayId < 0) return@execute
            val result = runCatching {
                val service = shell.service ?: error("Shizuku indisponível")
                service.launchChat(window.displayId,app.component.substringBefore('/'))
            }
            post { it.toast(if(result.isSuccess && result.getOrNull()==null) "ChatGPT solicitado ao navegador" else "Navegador recusou abertura do ChatGPT") }
        }
    }

    // Serialize display release with creation on the same IO executor.
    private fun releaseWindowDisplay(window: AppWindow) {
        val id = window.displayId
        window.displayId = -1
        window.launchReady = false
        if (id >= 0) shell.call { it.releaseDisplay(id) }
    }

    override fun closeWindow(window: AppWindow) {
        runCatching { io.execute { releaseWindowDisplay(window) } }
    }

    /** Closes a window left empty after the user backs out of its app. */
    private var lastMemoryRead=0L
    @Volatile private var renderMemoryLow=false
    private fun watchWindows() {
        if (!started) return
        val clock=SystemClock.uptimeMillis()
        if(clock-lastMemoryRead>=2000L) {
            lastMemoryRead=clock
            runCatching {
                val info=android.app.ActivityManager.MemoryInfo()
                getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(info)
                val snapshot=DeviceMemory(info.availMem,info.totalMem,info.lowMemory)
                renderMemoryLow=snapshot.low
                post { it.updateMemory(snapshot) }
            }
        }
        val s = scene ?: return
        val open = java.util.concurrent.CompletableFuture<List<AppWindow>>()
        view.queueEvent { open.complete(s.openWindows()) }
        val windows = runCatching { open.get(500, TimeUnit.MILLISECONDS) }.getOrNull() ?: return
        for (w in windows) {
            if (!started || w.closed || !w.launchReady || w.displayId < 0) continue
            if (w.desktop) {
                w.desktopTasks = shell.call { it.desktopTasks(w.displayId) } ?: "Shizuku indisponível"
                continue // A desktop may legitimately have no app tasks; do not auto-close it.
            }
            val now = SystemClock.uptimeMillis()
            val result = shell.call { it.hasContent(w.displayId) }
            if (result == 1 || result == -1) w.hadContent = true
            val age = now - maxOf(w.readyAt, resumedAt)
            if (w.health.observe(result, age, w.hadContent)) {
                val failed = !w.hadContent
                w.health.reset()
                post {
                    if (started && !w.closed && SystemClock.uptimeMillis() - resumedAt >= 3000L) {
                        it.close(w)
                        if (failed) it.toast("${w.app.label} não abriu em uma janela VR.")
                    }
                }
            }
        }
    }

    override fun launchOnPhone(component: String) = runOnUiThread {
        runCatching {
            startActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(ComponentName.unflattenFromString(component))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { post { it.toast("Couldn't open the app") } }
    }

    private var lastHandRetry = 0L
    override fun retryHands() {
        runOnUiThread {
            val now = SystemClock.uptimeMillis()
            if (!started || now - lastHandRetry < 2000L) return@runOnUiThread
            if (level >= ThermalGuard.Level.HOT || !cameraAllowed()) {
                post { it.toast("Câmera indisponível: temperatura ou permissão. Continue pelo olhar.") }
                return@runOnUiThread
            }
            lastHandRetry = now
            camera.retryHands()
            applyCamera()
        }
    }

    override fun settingsChanged() {
        stereo = prefs.stereo
        lensDirty = true
        runOnUiThread { if (!prefs.relativeMouse && view.hasPointerCapture()) view.releasePointerCapture(); applyCamera() }
    }

    override fun reconnect() = runOnUiThread(shell::bind)

    override fun rescan() {
        room.rescan()
        scene?.startScan()
    }

    override fun recenter() {
        if (!room.active) head.recenter()
        lookYaw = 0f
        lookPitch = 0f
        scene?.recentered()
    }

    // Android clipboard access is explicit, foreground only, and uses no shell privileges.
    override fun readClipboard(request:Long) = runOnUiThread {
        val value=if(started && hasWindowFocus()) runCatching {
            val manager=getSystemService(android.content.ClipboardManager::class.java)
            val clip=manager.primaryClip
            if(clip!=null && clip.itemCount>0) clip.getItemAt(0).text?.let {
                if(it.length<=SpatialClipboard.MAX_LENGTH) it.toString() else null
            } else null
        }.getOrNull() else null
        if(started) post { it.clipboardImported(request,value) }
    }

    override fun writeClipboard(request:Long,value:String) = runOnUiThread {
        val success=started && hasWindowFocus() && value.length<=SpatialClipboard.MAX_LENGTH && runCatching {
            val clip=android.content.ClipData.newPlainText("Minerva",value)
            clip.description.extras=android.os.PersistableBundle().apply {
                putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE,true)
            }
            getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(clip)
        }.isSuccess
        if(started) post { it.clipboardExported(request,success) }
    }

    override fun volume(step: Int): String {
        if (step != 0) audio.adjustStreamVolume(
            AudioManager.STREAM_MUSIC, if (step > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0,
        )
        return "${audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)}%"
    }

    override fun exit() = runOnUiThread(::finish)

    // ---------------------------------------------------------------- input

    // Single-screen mode: on the GL thread.
    private var touching = false
    private var touchPinching=false
    private var touchPinchSpan=0f
    private var touchMultiConsumed=false
    private var looking = false
    private var touchX = 0f
    private var touchY = 0f
    private var lookYaw = 0f
    private var lookPitch = 0f

    private var mouseDevice = -1
    private val mouseFrames = MouseFrameQueue()
    private fun mouseConnected(): Boolean = InputDevice.getDeviceIds().any { id ->
        InputDevice.getDevice(id)?.let { d -> !d.isVirtual && (d.supportsSource(InputDevice.SOURCE_MOUSE) || d.supportsSource(InputDevice.SOURCE_MOUSE_RELATIVE)) } == true
    }
    private fun reportMousePresence() {
        val connected = mouseConnected()
        val changed = mouseAttached != connected
        mouseAttached = connected
        if (!connected && changed) mouseFrames.reset()
        post { it.mousePresence(connected) }
        if (changed && started && prefs.s24Profile) applyCamera()
    }
    private val mouseDevices = object : android.hardware.input.InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = reportMousePresence()
        override fun onInputDeviceChanged(deviceId: Int) = reportMousePresence()
        override fun onInputDeviceRemoved(deviceId: Int) {
            reportMousePresence()
            if (deviceId != mouseDevice) return
            mouseDevice = -1
            mouseFrames.reset()
            if (view.hasPointerCapture()) view.releasePointerCapture()
            post { it.mouseOff() }
        }
    }

    private fun isMouse(e: MotionEvent) =
        e.isFromSource(InputDevice.SOURCE_MOUSE) || e.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE) ||
            (e.pointerCount > 0 && e.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE)

    // Intercept mouse events before Android translates them into ordinary screen taps.
    override fun dispatchTouchEvent(e: MotionEvent): Boolean =
        if (isMouse(e)) handleMouse(e, false) else super.dispatchTouchEvent(e)

    override fun dispatchGenericMotionEvent(e: MotionEvent): Boolean =
        if (isMouse(e)) handleMouse(e, false) else super.dispatchGenericMotionEvent(e)

    private fun handleMouse(e: MotionEvent, captured: Boolean): Boolean {
        if (!started) return true
        mouseDevice = e.deviceId
        if (!mouseAttached) { mouseAttached = true; if (prefs.s24Profile) applyCamera() }
        val action = e.actionMasked
        if (action == MotionEvent.ACTION_CANCEL) { mouseFrames.reset(); return true }
        if (action == MotionEvent.ACTION_HOVER_EXIT || action == MotionEvent.ACTION_HOVER_ENTER) return true
        val relative = captured || e.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE)
        val move = action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_HOVER_MOVE
        var mask = e.buttonState
        if (action == MotionEvent.ACTION_BUTTON_PRESS) mask = mask or e.actionButton
        if (action == MotionEvent.ACTION_BUTTON_RELEASE) mask = mask and e.actionButton.inv()
        if (action == MotionEvent.ACTION_DOWN && mask == 0) mask = MotionEvent.BUTTON_PRIMARY
        if (action == MotionEvent.ACTION_UP) mask = e.buttonState and MotionEvent.BUTTON_PRIMARY.inv()
        var x=e.x; var y=e.y
        if (relative && move) for (i in 0 until e.historySize) { x+=e.getHistoricalX(i); y+=e.getHistoricalY(i) }
        // UI coordinates belong to the actual View, not to the eye render target.
        val vw=view.width.coerceAtLeast(1); val vh=view.height.coerceAtLeast(1)
        val h = if (action == MotionEvent.ACTION_SCROLL) e.getAxisValue(MotionEvent.AXIS_HSCROLL) else 0f
        val v = if (action == MotionEvent.ACTION_SCROLL) e.getAxisValue(MotionEvent.AXIS_VSCROLL) else 0f
        val buttons = mask
        // Capture hides the Android pointer and delivers unbounded relative movement.
        // If capture is unavailable, absolute coordinates still drive the spatial ray.
        if (prefs.relativeMouse && stereo && move && !relative && buttons == 0 && !view.hasPointerCapture() && hasWindowFocus()) {
            view.requestFocus()
            view.requestPointerCapture()
        }
        // Motion is delivered on the same frame as the pose and hit geometry used to draw the cursor.
        mouseFrames.offer(MousePacket(x,y,relative,move,buttons,vw,vh,stereo,h,v))
        return true
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val action = e.actionMasked
        val x = e.x
        val y = e.y
        val span=if(e.pointerCount>=2)hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1)) else 0f
        post { s ->
            if (stereo) {
                // Cardboard button: touching anywhere on the screen means "click".
                if (action == MotionEvent.ACTION_DOWN) s.press()
                else if (action == MotionEvent.ACTION_UP) s.release()
                else if (action == MotionEvent.ACTION_CANCEL) s.cancelPress()
                return@post
            }
            when (action) {
                MotionEvent.ACTION_DOWN -> {
                    touching = true
                    touchPinching=false;touchMultiConsumed=false;touchPinchSpan=0f
                    s.beginDirectTouch()
                    touchX = x; touchY = y
                    aim(s)
                    looking = !s.press()
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    if(!touchMultiConsumed&&span>12f&&s.beginMascotPinch()){
                        touchPinching=true;touchMultiConsumed=true;touchPinchSpan=span;looking=false
                    }
                }
                MotionEvent.ACTION_POINTER_UP -> {
                    if(touchPinching){touchPinching=false;s.cancelPress()}
                }
                MotionEvent.ACTION_MOVE -> {
                    if(touchMultiConsumed){if(touchPinching&&span>0f)s.mascotPinch(span/touchPinchSpan);return@post}
                    if (looking) {
                        lookYaw += (x - touchX) * MONO_FOV / height
                        lookPitch = (lookPitch + (y - touchY) * MONO_FOV / height).coerceIn(-80f, 80f)
                    }
                    touchX = x; touchY = y
                    aim(s)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    touchX = x; touchY = y
                    aim(s)
                    if (action == MotionEvent.ACTION_CANCEL||touchMultiConsumed) s.cancelPress() else s.release()
                    touchPinching=false;touchMultiConsumed=false
                    s.endDirectTouch()
                    touching = false
                    looking = false
                }
            }
        }
        return true
    }

    override fun onGenericMotionEvent(e: MotionEvent): Boolean {
        if (e.actionMasked != MotionEvent.ACTION_SCROLL) return super.onGenericMotionEvent(e)
        val h = e.getAxisValue(MotionEvent.AXIS_HSCROLL)
        val v = e.getAxisValue(MotionEvent.AXIS_VSCROLL)
        post { it.onScroll(h, v) }
        return true
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val down = e.action == KeyEvent.ACTION_DOWN
        val gamepad = e.isFromSource(InputDevice.SOURCE_GAMEPAD)
        when (e.keyCode) {
            // The screen is unreachable inside a headset: volume up = click (hold = drag), volume down = home view.
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_HEADSETHOOK -> {
                if (!stereo && e.keyCode == KeyEvent.KEYCODE_VOLUME_UP) return super.dispatchKeyEvent(e)
                if (e.repeatCount == 0) post { if (down) it.press() else it.release() }
            }
            KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_Y -> {
                if (!stereo && e.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) return super.dispatchKeyEvent(e)
                if (down && e.repeatCount == 0) post { it.onHome() }
            }
            KeyEvent.KEYCODE_BUTTON_L1 -> if (down && e.repeatCount == 0) toggleWake()
            KeyEvent.KEYCODE_BUTTON_X -> if (down && e.repeatCount == 0) requestVoice()
            KeyEvent.KEYCODE_BUTTON_B -> if (down && e.repeatCount == 0) post { it.onBack() }
            KeyEvent.KEYCODE_BACK -> return super.dispatchKeyEvent(e)
            else -> {
                if (gamepad || e.isSystem) return super.dispatchKeyEvent(e)
                if (started && (e.action==KeyEvent.ACTION_DOWN || e.action==KeyEvent.ACTION_UP))
                    mouseFrames.offer(MousePacket.keyboard(KeyboardPacket(e.deviceId,e.action,e.keyCode,e.metaState,e.repeatCount,e.unicodeChar)))
            }
        }
        return true
    }

    // ---------------------------------------------------------------- rendering

    private var width = 1
    private var height = 1
    private var lastFrame = 0L
    private lateinit var lens: LensGeometry
    private lateinit var lensProgram: Program
    private var lensMesh = 0
    private var eyes: Target? = null
    private val headM = FloatArray(16)
    private val view4 = FloatArray(16)
    private val proj = FloatArray(16)
    private val viewProj = FloatArray(16)
    private val tans = FloatArray(4)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        if (scene != null) {
            // The system took the GL context back; exit cleanly instead of running half-broken.
            exit()
            return
        }
        lensProgram = Program(Shaders.LENS_V, Shaders.LENS_F)
        scene = Scene(this, prefs, shell, thermal, room, this).also { if (apps.isNotEmpty()) it.setApps(apps) }
        runOnUiThread { applyCamera(); reportMousePresence() } // don't lose requests that arrived before the scene
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w
        height = h
        lensDirty = true
    }

    override fun onDrawFrame(gl: GL10?) {
        val s = scene ?: return
        val now = System.nanoTime()
        val raw = if (lastFrame == 0L) 1f / 60f else (now - lastFrame) * 1e-9f
        val dt = raw.coerceIn(0.001f, 0.05f)
        lastFrame = now
        val mode = prefs.renderMode
        renderPolicy.tune(prefs.s24Profile)
        renderPolicy.memory(renderMemoryLow)
        renderPolicy.constrain(mode, level.ordinal)
        if (statSince == 0L || raw > 1f) { statSince = now; statFrames = 0; statWorst = 0f }
        statFrames++
        statWorst = max(statWorst, raw)
        if (now - statSince > 2_000_000_000L) {
            val fps = (statFrames * 1_000_000_000L / (now - statSince)).toInt()
            val worst = (statWorst * 1000).toInt()
            renderPolicy.sample(fps, worst, mode, level.ordinal)
            s.renderStats(fps, worst, if (stereo) renderPolicy.scale else 1f)
            android.util.Log.i("Minerva", "frame: $fps/s worst=${worst}ms heat=$level scale=${renderPolicy.scale}")
            statFrames = 0
            statWorst = 0f
            statSince = now
        }
        if (activeRenderScale != renderPolicy.scale) {
            activeRenderScale = renderPolicy.scale
            eyesDirty = true
        }

        if (!room.active && prefs.environment == Environment.CAMERA && uploadedCameraSerial != camera.frameSerial) {
            synchronized(camera.lock) {
                camera.frame?.let(s.environment::uploadCamera)
                uploadedCameraSerial = camera.frameSerial
            }
        }
        if (stereo || room.active) head.read(headM, rotation)
        motion = max(head.turnRate, motion - dt * 2.5f)
        if (room.active && room.stalledFor > STALL_MS) recoverRoom(s)
        try {
            if (room.update(head, headM, dt, rotation, width, height)) s.environment.paintRoom(room, if (room.fresh) motion else 99f)
            // Hand tracking doesn't depend on positional tracking: it runs on every new camera frame even when tracking is lost.
            if (room.newFrame) {
                // Lens intrinsics arrive with the first tracked pose; until then hand position can't be computed.
                if (prefs.hands && !camera.handsSuspended && room.lens[0] > 0f) {
                    val flip = rotation == Surface.ROTATION_270
                    // If the previous frame's hand image is ready, hand it to the worker; start reading the next one without waiting.
                    var taken = false
                    if (s.environment.takeHands { camera.handBuffer(HAND_W, HAND_H).also { taken = it != null } })
                        camera.submitBuffer(HAND_W, HAND_H, room.lens, flip, true)
                    else if (taken) camera.submitBuffer(HAND_W, HAND_H, room.lens, flip, false)
                    if (camera.wantsHands()) s.environment.startHands(room, HAND_W, HAND_H, flip)
                }
            }
        } catch (e: Exception) {
            // If scanning breaks, don't crash; fall back to the previous mode.
            android.util.Log.e("Vision", "room scanning stopped", e)
            room.pause()
            s.environment.dropRoom()
            s.cancelScan("Room scanning stopped")
            runOnUiThread {
                roomOpened = false
                applyCamera()
            }
        }
        s.setHead(room.position)
        if (stereo) {
            s.setRay(-headM[8], -headM[9], -headM[10], true)
        } else aim(s)
        s.pointWithHand(headM, dt, stereo, touching)
        s.update(dt)
        for (packet in mouseFrames.drain()) {
            if (packet.cancel) { s.cancelQueuedMouse(); s.resetKeyboardInput() }
            else if (packet.key != null) { val k=packet.key; s.onKey(k.action,k.code,k.meta,k.device,k.repeat,k.unicode) }
            else if (s.mouseInput(packet.x,packet.y,packet.relative,packet.move,packet.buttons,
                    packet.width,packet.height,packet.stereo,packet.scrollH,packet.scrollV))
                runOnUiThread { if (view.hasPointerCapture()) view.releasePointerCapture() }
        }
        if (stereo) drawStereo(s) else drawMono(s)
        recordDemo(s, dt)
    }

    /**
     * ARCore sometimes (when the phone heats up and the CPU slows) can't keep up and stalls: hand tracking and the room view freeze.
     * It is restarted first; if that happens three times in a minute, room tracking is dropped and the camera continues in simple mode.
     */
    private fun recoverRoom(s: Scene) {
        val now = android.os.SystemClock.uptimeMillis()
        while (roomRestarts.isNotEmpty() && now - roomRestarts.first() > 60_000) roomRestarts.removeFirst()
        roomRestarts.addLast(now)
        room.pause()
        if (roomRestarts.size < 3 && room.resume()) {
            android.util.Log.w("Vision", "room tracking stalled (${room.stalledFor} ms), restarted")
            return
        }
        android.util.Log.w("Vision", "room tracking keeps stalling, switching to simple mode")
        s.environment.dropRoom()
        s.cancelScan("Room tracking stalled, switched to simple mode")
        runOnUiThread {
            roomOpened = false
            applyCamera()
        }
    }

    /** In single-screen mode the ray passes under the finger. */
    private fun aim(s: Scene) {
        // While the room is tracked the phone acts like a window: its sensors give the direction.
        if (!room.active) {
            Matrix.setRotateM(headM, 0, lookYaw, 0f, 1f, 0f)
            Matrix.rotateM(headM, 0, lookPitch, 1f, 0f, 0f)
        }
        val t = tan(MONO_FOV / 2 * PI / 180).toFloat()
        val x = if (touching) (touchX / width * 2 - 1) * t * width / height else 0f
        val y = if (touching) (1 - touchY / height * 2) * t else 0f
        val n = hypot(hypot(x, y), 1f)
        fun axis(i: Int) = (headM[i] * x + headM[4 + i] * y - headM[8 + i]) / n
        s.setRay(axis(0), axis(1), axis(2), touching)
    }

    private fun drawMono(s: Scene) {
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        glViewport(0, 0, width, height)
        val t = tan(MONO_FOV / 2 * PI / 180).toFloat()
        val a = t * width / height
        drawEye(s, -a, -t, a, t, 0f)
    }

    private fun drawStereo(s: Scene) {
        if (lensDirty) rebuildLens()
        if (eyesDirty) resizeEyes()
        val target = eyes ?: return
        val half = prefs.ipdMm / 2000f
        target.bind()
        val w = target.width / 2
        for (eye in 0..1) {
            glViewport(eye * w, 0, w, target.height)
            if (eye == 0) drawEye(s, -lens.outer, -lens.vertical, lens.inner, lens.vertical, -half)
            else drawEye(s, -lens.inner, -lens.vertical, lens.outer, lens.vertical, half)
        }
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        glViewport(0, 0, width, height)
        glDisable(GL_BLEND)
        glClearColor(0f, 0f, 0f, 1f)
        glClear(GL_COLOR_BUFFER_BIT)
        lensProgram.use()
        Gl.bind(0, target.tex)
        glUniform1i(lensProgram["uTex"], 0)
        glUniform1f(lensProgram["uCenterWeight"],VisualProfile.centerWeight(prefs.visualMode,activeRenderScale))
        glUniform1f(lensProgram["uVisualBrightness"],VisualProfile.brightness(prefs.visualBrightness))
        glUniform1f(lensProgram["uVisualWarmth"],VisualProfile.warmth(prefs.visualWarmth))
        glBindBuffer(GL_ARRAY_BUFFER, lensMesh)
        glEnableVertexAttribArray(0)
        glEnableVertexAttribArray(1)
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 20, 0)
        glVertexAttribPointer(1, 3, GL_FLOAT, false, 20, 8)
        glDrawArrays(GL_TRIANGLES, 0, MESH * MESH * 6 * 2)
        glDisableVertexAttribArray(1)
    }

    private val eyeShift = FloatArray(16)
    private val eyeViewScratch = FloatArray(16)
    private fun drawEye(s: Scene, l: Float, b: Float, r: Float, t: Float, eyeX: Float, head: FloatArray = headM) {
        tans[0] = l; tans[1] = b; tans[2] = r; tans[3] = t
        Matrix.frustumM(proj, 0, l * NEAR, r * NEAR, b * NEAR, t * NEAR, NEAR, 50f)
        Matrix.transposeM(view4, 0, head, 0)
        Matrix.translateM(view4, 0, -room.position[0], -room.position[1], -room.position[2])
        val shift = eyeShift
        Matrix.setIdentityM(shift, 0)
        shift[12] = -eyeX
        val eyeView = eyeViewScratch
        Matrix.multiplyMM(eyeView, 0, shift, 0, view4, 0)
        Matrix.multiplyMM(viewProj, 0, proj, 0, eyeView, 0)
        s.draw(head, viewProj, tans)
    }

    // ---------------------------------------------------------------- demo video

    private var recorder: DemoRecorder? = null
    private var demoFailed = false
    private var demoLast = 0L
    private var demoHeadReady = false
    /** Head direction smoothed like a camera rig: small jitters don't show in the video. */
    private val demoHead = FloatArray(16)

    /** When on, every ~33 ms renders and records a flat undistorted view, separate from the headset view. */
    private fun recordDemo(s: Scene, dt: Float) {
        if (!prefs.demo || !started || level >= ThermalGuard.Level.HOT) return stopDemo()
        if (recorder == null && !demoFailed) {
            recorder = DemoRecorder.start(this)
            if (recorder == null) {
                demoFailed = true
                s.toast("Demo recording couldn't start on this phone")
            }
            demoHeadReady = false
        }
        val r = recorder ?: return
        smoothDemoHead(dt)
        val now = System.nanoTime()
        if (now - demoLast < 1_000_000_000L / DemoRecorder.FPS - 3_000_000L) return
        demoLast = now
        val ok = r.frame(now) {
            glBindFramebuffer(GL_FRAMEBUFFER, 0)
            glViewport(0, 0, DemoRecorder.WIDTH, DemoRecorder.HEIGHT)
            drawEye(s, -DEMO_TAN_X, -DEMO_TAN_Y, DEMO_TAN_X, DEMO_TAN_Y, 0f, demoHead)
        }
        if (!ok) {
            android.util.Log.w("Vision", "could not render demo frame")
            stopDemo()
            demoFailed = true
        }
    }

    private fun stopDemo() {
        val r = recorder ?: return
        recorder = null
        r.stop()
    }

    private fun smoothDemoHead(dt: Float) {
        if (!demoHeadReady) {
            headM.copyInto(demoHead)
            demoHeadReady = true
            return
        }
        val k = 1f - kotlin.math.exp(-dt * 7f)
        // Forward (z) and up (y) axes are smoothed, then re-orthogonalized.
        for (i in 4..6) demoHead[i] += (headM[i] - demoHead[i]) * k
        for (i in 8..10) demoHead[i] += (headM[i] - demoHead[i]) * k
        fun norm(o: Int) {
            val n = kotlin.math.sqrt(demoHead[o] * demoHead[o] + demoHead[o + 1] * demoHead[o + 1] + demoHead[o + 2] * demoHead[o + 2]).coerceAtLeast(1e-6f)
            for (i in o..o + 2) demoHead[i] /= n
        }
        norm(8)
        // x = y × z, y = z × x
        val y0 = demoHead[4]; val y1 = demoHead[5]; val y2 = demoHead[6]
        val z0 = demoHead[8]; val z1 = demoHead[9]; val z2 = demoHead[10]
        demoHead[0] = y1 * z2 - y2 * z1; demoHead[1] = y2 * z0 - y0 * z2; demoHead[2] = y0 * z1 - y1 * z0
        norm(0)
        demoHead[4] = z1 * demoHead[2] - z2 * demoHead[1]
        demoHead[5] = z2 * demoHead[0] - z0 * demoHead[2]
        demoHead[6] = z0 * demoHead[1] - z1 * demoHead[0]
        demoHead[3] = 0f; demoHead[7] = 0f; demoHead[11] = 0f
        demoHead[12] = 0f; demoHead[13] = 0f; demoHead[14] = 0f; demoHead[15] = 1f
    }

    private fun rebuildLens() {
        lensDirty = false
        val metrics = resources.displayMetrics
        val w = width / metrics.xdpi * 0.0254f
        val h = height / metrics.ydpi * 0.0254f
        lens = LensGeometry(w, h, prefs.ipdMm / 1000f, prefs.lensMm / 1000f, prefs.distortion / 100f)

        val data = FloatArray(MESH * MESH * 6 * 2 * 5)
        val uv = FloatArray(2)
        var n = 0
        for (eye in 0..1) for (j in 0 until MESH) for (i in 0 until MESH)
            for ((di, dj) in CORNERS) {
                val u = (i + di) / MESH.toFloat()
                val v = (j + dj) / MESH.toFloat()
                lens.leftEyeUv(u, v, uv)
                // The right eye is a mirror image of the left eye.
                data[n++] = if (eye == 0) u - 1f else 1f - u
                data[n++] = v * 2f - 1f
                data[n++] = if (eye == 0) uv[0] else 1f - uv[0]
                data[n++] = uv[1]
                data[n++] = eye.toFloat()
            }
        if (lensMesh != 0) glDeleteBuffers(1, intArrayOf(lensMesh), 0)
        lensMesh = Gl.buffer(data)

        eyesDirty = true
    }

    private fun resizeEyes() {
        eyesDirty = false
        val metrics = resources.displayMetrics
        // At the center, 1 = the screen's native resolution.
        val quality = activeRenderScale
        val density = prefs.lensMm / 1000f * metrics.xdpi / 0.0254f * quality
        val ew = max(64, ((lens.outer + lens.inner) * density).toInt())
        val eh = max(64, (lens.vertical * 2 * density).toInt())
        if (eyes?.width != ew * 2 || eyes?.height != eh) {
            eyes?.release()
            eyes = Target(ew * 2, eh)
        }
    }

    private companion object {
        const val MONO_FOV = 66f
        const val NEAR = 0.05f
        const val MESH = 32
        const val STALL_MS = 1500L
        /** Demo video: 70 degrees horizontal, 16:9 (same as the camera's sharp field of view). */
        const val DEMO_TAN_X = 0.7002f
        const val DEMO_TAN_Y = 0.3939f
        /** Render at 1.4x the screen and downsample: sharper edges, no text shimmer. More is unnoticeable and only adds heat. */
        const val MAX_QUALITY = 1.4f
        const val HAND_W = 640
        const val HAND_H = 360
        val CORNERS = listOf(0 to 0, 1 to 0, 0 to 1, 0 to 1, 1 to 0, 1 to 1)
    }
}

/** RGBA8888, no depth, GLES3; EGL_RECORDABLE_ANDROID when possible (can render into a video encoder). */
private object RecordableConfigChooser : GLSurfaceView.EGLConfigChooser {
    private const val RECORDABLE = 0x3142
    private const val ES3 = 0x40

    override fun chooseConfig(egl: javax.microedition.khronos.egl.EGL10, display: javax.microedition.khronos.egl.EGLDisplay): EGLConfig {
        fun pick(recordable: Boolean): EGLConfig? {
            val attrs = mutableListOf(
                javax.microedition.khronos.egl.EGL10.EGL_RED_SIZE, 8,
                javax.microedition.khronos.egl.EGL10.EGL_GREEN_SIZE, 8,
                javax.microedition.khronos.egl.EGL10.EGL_BLUE_SIZE, 8,
                javax.microedition.khronos.egl.EGL10.EGL_ALPHA_SIZE, 8,
                javax.microedition.khronos.egl.EGL10.EGL_DEPTH_SIZE, 0,
                javax.microedition.khronos.egl.EGL10.EGL_RENDERABLE_TYPE, ES3,
            )
            if (recordable) attrs += listOf(RECORDABLE, 1)
            attrs += javax.microedition.khronos.egl.EGL10.EGL_NONE
            val configs = arrayOfNulls<EGLConfig>(16)
            val count = IntArray(1)
            if (!egl.eglChooseConfig(display, attrs.toIntArray(), configs, configs.size, count) || count[0] == 0) return null
            // Pick an exact 8-8-8-8 config (configs with deeper buffers may come first in the list).
            val value = IntArray(1)
            fun size(c: EGLConfig, a: Int) = if (egl.eglGetConfigAttrib(display, c, a, value)) value[0] else -1
            return configs.take(count[0]).filterNotNull().firstOrNull { c ->
                size(c, javax.microedition.khronos.egl.EGL10.EGL_RED_SIZE) == 8 && size(c, javax.microedition.khronos.egl.EGL10.EGL_ALPHA_SIZE) == 8 &&
                    size(c, javax.microedition.khronos.egl.EGL10.EGL_DEPTH_SIZE) == 0
            } ?: configs[0]
        }
        return pick(true) ?: pick(false) ?: error("no suitable EGL config")
    }
}
