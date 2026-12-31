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
    private var statFrames = 0
    private var statWorst = 0f
    private var statSince = 0L
    /** Restart times when ARCore stalls; if it happens often, fall back to simple mode. */
    private val roomRestarts = ArrayDeque<Long>()
    /** There is one camera: CameraX must wait while room scanning is starting. */
    private var roomPending = false
    private var started = false
    @Volatile private var scanWanted = true
    private val io = Executors.newSingleThreadScheduledExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private lateinit var speaker: AssistantSpeech
    private var lastAnswer = ""
    private var speechEpoch = 0
    private var wakeArmed = false
    private var wakeUntil = 0L
    private var wakeAttempts = 0
    private var wakeRestart: Runnable? = null
    private var wakeDeadline: Runnable? = null
    private var permissionForWake = false

    override fun toggleWake() = runOnUiThread {
        if (!started || isFinishing) return@runOnUiThread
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
        wakeUntil = SystemClock.uptimeMillis() + WakePhrase.SESSION_MS
        wakeAttempts = 0
        wakeDeadline = Runnable { if (wakeArmed) endWake("Sessão de ativação encerrada") }.also {
            main.postDelayed(it, WakePhrase.SESSION_MS)
        }
        nextWake()
    }

    private fun endWake(message: String = "") {
        wakeArmed = false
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
            SystemClock.uptimeMillis() >= wakeUntil || wakeAttempts >= WakePhrase.MAX_ATTEMPTS) {
            endWake("Sessão de ativação encerrada"); return
        }
        wakeAttempts++
        beginVoice(true)
    }

    private fun retryWake() {
        if (!wakeArmed) return
        post { it.voiceIndicator("Ei, Link · aguardando", true) }
        wakeRestart?.let { main.removeCallbacks(it) }
        wakeRestart = Runnable { wakeRestart = null; nextWake() }.also { main.postDelayed(it, 1200) }
    }

    override fun replayAssistant() = runOnUiThread {
        if (!started || isFinishing) return@runOnUiThread
        if (recognizer != null || wakeArmed) { post { it.toast("Encerre a escuta antes de reproduzir") }; return@runOnUiThread }
        if (lastAnswer.isBlank()) { post { it.toast("Nenhuma resposta para reproduzir") }; return@runOnUiThread }
        speaker.speak(lastAnswer, prefs.speechRate)
    }

    override fun silenceAssistant() = runOnUiThread {
        speechEpoch++
        speaker.stop()
    }
    private val assistantExecutor = Executors.newSingleThreadExecutor()
    private var assistantJob: java.util.concurrent.Future<*>? = null
    private var assistantGeneration = 0
    private fun handlePhrase(phrase: String) {
        val question = AssistantQuestion.extract(phrase)
        if (question == null) { post { it.voiceCommand(phrase) }; return }
        if (question.isBlank()) { post { it.toast("Diga: pergunte à IA, seguido da pergunta") }; return }
        val config = AssistantClient.config(this)
        if (config == null) { post { it.showAssistant(question, "IA desativada. Configure o servidor na tela inicial.") }; return }
        if (assistantJob?.isDone == false) { post { it.toast("Já existe uma pergunta em andamento") }; return }
        val generation = ++assistantGeneration
        val answerSpeechEpoch = speechEpoch
        lastAnswer = ""
        post { it.showAssistant(question, "Consultando a IA…") }
        assistantJob = assistantExecutor.submit {
            val answer = AssistantClient.ask(config, question)
            main.post {
                if (started && generation == assistantGeneration) {
                    lastAnswer = answer
                    post { it.showAssistant(question, answer, false) }
                    if (prefs.speakAnswers && recognizer == null && !wakeArmed && speechEpoch == answerSpeechEpoch) {
                        speaker.speak(answer, prefs.speechRate)
                    }
                }
            }
        }
    }
    private var voiceTimeout: Runnable? = null
    private val voicePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val wasWake = permissionForWake
        permissionForWake = false
        if (granted && started) {
            if (wasWake) post { it.toast("Microfone autorizado. Selecione ativação novamente") }
            else beginVoice()
        } else if (started) post { it.toast("Microfone não autorizado") }
    }

    override fun requestVoice() = runOnUiThread {
        if (!started || isFinishing) return@runOnUiThread
        speechEpoch++
        speaker.stop()
        if (wakeArmed) { endWake("Ativação encerrada"); return@runOnUiThread }
        if (recognizer != null) {
            stopVoice()
            post { it.toast("Escuta encerrada") }
        } else if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            permissionForWake = false
            voicePermission.launch(android.Manifest.permission.RECORD_AUDIO)
        } else beginVoice()
    }

    private fun stopVoice() {
        voiceTimeout?.let { main.removeCallbacks(it) }
        voiceTimeout = null
        val current = recognizer
        recognizer = null
        current?.let { runCatching { it.cancel() }; runCatching { it.destroy() } }
        if (::view.isInitialized) post { it.voiceIndicator(if (wakeArmed) "Ei, Link · aguardando" else "", wakeArmed) }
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
                override fun onReadyForSpeech(params: Bundle?) { if (recognizer === current) post { it.voiceIndicator(if (wake) "Ouvindo: Ei, Link" else "Microfone ativo", wake) } }
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
                override fun onError(error: Int) {
                    if (recognizer !== current) return
                    stopVoice()
                    if (wake && wakeArmed && error in listOf(SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) retryWake()
                    else if (wake) endWake("Ativação indisponível ($error)")
                    else if (started) post { it.toast("Voz indisponível ou não reconhecida. Tente novamente ($error)") }
                }
                override fun onResults(results: Bundle?) {
                    if (recognizer !== current) return
                    val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    stopVoice()
                    if (!started) return
                    if (wake) {
                        if (wakeArmed && WakePhrase.matches(phrase.orEmpty())) {
                            endWake()
                            post { it.toast("Link ativado. Diga seu comando") }
                            beginVoice()
                        } else if (wakeArmed) retryWake()
                    } else if (phrase.isNullOrBlank()) post { it.toast("Nenhum comando reconhecido") }
                    else handlePhrase(phrase)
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
                    if (wake && wakeArmed) retryWake()
                    else if (started) post { it.toast("Tempo de escuta encerrado") }
                }
            }.also { main.postDelayed(it, 12000) }
            post { it.voiceIndicator(if (wake) "Ei, Link · iniciando" else "Microfone ativo", wake) }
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
        speaker = AssistantSpeech(this) { message -> if (started) post { it.toast(message) } }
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
        }
        setContentView(view)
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
        started = true
        head.start()
        thermal.start()
        view.onResume()
        applyCamera()
        // Reattach app displays that were stopped while in the background.
        post { s -> s.openWindows().forEach { w -> shell.call { it.setSurface(w.displayId, w.surface) } } }
    }

    override fun onPause() {
        if (wakeArmed) endWake()
        else stopVoice()
        super.onPause()
    }

    override fun onStop() {
        endWake()
        speechEpoch++
        speaker.stop()
        assistantGeneration++
        assistantJob?.cancel(true)
        assistantJob = null
        stopVoice()
        // Nothing runs in the background: sensors, camera, GPU and virtual displays stop.
        post { s -> s.openWindows().forEach { w -> shell.call { it.setSurface(w.displayId, null) } } }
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
        endWake()
        speaker.close()
        assistantExecutor.shutdownNow()
        stopVoice()
        getSystemService(DisplayManager::class.java).unregisterDisplayListener(displayListener)
        camera.close()
        io.shutdownNow()
        Thread { if (io.awaitTermination(5, TimeUnit.SECONDS)) room.close() }.start()
        // Killing the service process also closes all virtual displays.
        shell.unbind()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideBars()
    }

    private fun hideBars() = window.insetsController?.run {
        systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsets.Type.systemBars())
    }

    private fun post(block: (Scene) -> Unit): Unit = view.queueEvent { scene?.let(block) }

    // ---------------------------------------------------------------- heat and camera

    private fun onHeat(next: ThermalGuard.Level) {
        // By design, resolution and refresh rate never drop with heat. Heat is limited by stopping the
        // camera (43 °C) and leaving VR (47 °C).
        level = next
        when (next) {
            ThermalGuard.Level.HOT -> {
                if (wakeArmed) endWake("Ativação pausada por temperatura")
                post { it.toast("Phone is warm: camera paused (hand and room tracking stopped)") }
                applyCamera()
            }
            ThermalGuard.Level.CRITICAL -> {
                Toast.makeText(this, "VR was closed because the phone got too hot. Let it cool down for a bit.", Toast.LENGTH_LONG).show()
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
        if (roomOpened) {
            if (!allowed) {
                // Pause ARCore on the GL thread while rendering continues.
                if (room.active) view.queueEvent {
                    room.pause()
                    scene?.cancelScan("Phone is warm, camera paused")
                }
                camera.handsStopped()
                return
            }
            camera.configure(passthrough = false, hands = false)
            if (room.active || room.resume()) {
                if (!prefs.hands) camera.handsStopped()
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
        if (!allowed && passthrough) post { it.environment.select(0) }
        else post { it.environment.select(prefs.environment) }
        camera.configure(allowed && passthrough, allowed && prefs.hands)
    }

    private val pinchSink = object : PinchDetector.Sink {
        override fun onPinchDown() = post { it.handPress() }
        override fun onHand(tips: FloatArray, closeness: Float, depth: Float, palm: Float) = post { it.handAt(tips, closeness, depth, palm) }
        override fun onHandLost() = post { it.handGone() }
        override fun onPinchUp() = post { it.handRelease() }
    }

    // ---------------------------------------------------------------- Scene.Host (called from the GL thread)

    override fun openWindow(window: AppWindow) {
        val w = window.pixelW
        val h = window.pixelH
        io.execute {
            if (window.closed) return@execute
            val error = try {
                val service = shell.service ?: error("Shizuku is not connected")
                window.displayId = service.createDisplay("Vision: ${window.app.label}", w, h, AppWindow.DPI, window.surface)
                service.launch(window.displayId, window.app.component)
            } catch (e: Exception) {
                Log.e("Vision", "window", e)
                e.message ?: e.javaClass.simpleName
            }
            if (window.closed) shell.call { it.releaseDisplay(window.displayId) }
            else if (error != null) {
                Log.e("Vision", "launch: $error")
                post {
                    it.close(window)
                    it.toast("Couldn't open ${window.app.label}. Long-press its icon to open it on the phone")
                }
            }
        }
    }

    override fun closeWindow(window: AppWindow) {
        if (window.displayId >= 0) runCatching { io.execute { shell.call { it.releaseDisplay(window.displayId) } } }
    }

    /** Closes a window left empty after the user backs out of its app. */
    private fun watchWindows() {
        val s = scene ?: return
        val open = java.util.concurrent.CompletableFuture<List<AppWindow>>()
        view.queueEvent { open.complete(s.openWindows()) }
        val windows = runCatching { open.get(500, TimeUnit.MILLISECONDS) }.getOrNull() ?: return
        for (w in windows) {
            if (w.displayId < 0) continue
            when (shell.call { it.hasContent(w.displayId) }) {
                1 -> w.hadContent = true
                -1 -> w.hadContent = true // Can't be queried on this ROM: keep the window, the user closes it.
                0 -> {
                    val failed = !w.hadContent
                    if (failed && SystemClock.uptimeMillis() - w.launchedAt < 8000) continue
                    post {
                        it.close(w)
                        if (failed) it.toast("${w.app.label} didn't open in a window")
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

    override fun settingsChanged() {
        stereo = prefs.stereo
        lensDirty = true
        runOnUiThread(::applyCamera)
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
    private var looking = false
    private var touchX = 0f
    private var touchY = 0f
    private var lookYaw = 0f
    private var lookPitch = 0f

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val action = e.actionMasked
        val x = e.x
        val y = e.y
        post { s ->
            if (stereo) {
                // Cardboard button: touching anywhere on the screen means "click".
                if (action == MotionEvent.ACTION_DOWN) s.press()
                else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) s.release()
                return@post
            }
            when (action) {
                MotionEvent.ACTION_DOWN -> {
                    touching = true
                    touchX = x; touchY = y
                    aim(s)
                    looking = !s.press()
                }
                MotionEvent.ACTION_MOVE -> {
                    if (looking) {
                        lookYaw += (x - touchX) * MONO_FOV / height
                        lookPitch = (lookPitch + (y - touchY) * MONO_FOV / height).coerceIn(-80f, 80f)
                    }
                    touchX = x; touchY = y
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    aim(s)
                    s.release()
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
                val action = e.action; val code = e.keyCode; val meta = e.metaState
                post { it.onKey(action, code, meta) }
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
        runOnUiThread(::applyCamera) // don't lose requests that arrived before the scene
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w
        height = h
        lensDirty = true
    }

    override fun onDrawFrame(gl: GL10?) {
        val s = scene ?: return
        val now = System.nanoTime()
        val dt = ((now - lastFrame) * 1e-9f).coerceIn(0.001f, 0.05f)
        lastFrame = now
        statFrames++
        statWorst = max(statWorst, dt)
        if (now - statSince > 2_000_000_000L) {
            android.util.Log.i("Vision", "frame: ${statFrames * 1_000_000_000L / (now - statSince)}/s worst=${(statWorst * 1000).toInt()}ms heat=$level")
            statFrames = 0
            statWorst = 0f
            statSince = now
        }

        if (!room.active && prefs.environment == Environment.CAMERA) synchronized(camera.lock) { camera.frame?.let(s.environment::uploadCamera) }
        if (stereo || room.active) head.read(headM, rotation)
        motion = max(head.turnRate, motion - dt * 2.5f)
        if (room.active && room.stalledFor > STALL_MS) recoverRoom(s)
        try {
            if (room.update(head, headM, dt, rotation, width, height)) s.environment.paintRoom(room, if (room.fresh) motion else 99f)
            // Hand tracking doesn't depend on positional tracking: it runs on every new camera frame even when tracking is lost.
            if (room.newFrame) {
                // Lens intrinsics arrive with the first tracked pose; until then hand position can't be computed.
                if (prefs.hands && room.lens[0] > 0f) {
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
        glBindBuffer(GL_ARRAY_BUFFER, lensMesh)
        glEnableVertexAttribArray(0)
        glEnableVertexAttribArray(1)
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 20, 0)
        glVertexAttribPointer(1, 3, GL_FLOAT, false, 20, 8)
        glDrawArrays(GL_TRIANGLES, 0, MESH * MESH * 6 * 2)
        glDisableVertexAttribArray(1)
    }

    private fun drawEye(s: Scene, l: Float, b: Float, r: Float, t: Float, eyeX: Float, head: FloatArray = headM) {
        tans[0] = l; tans[1] = b; tans[2] = r; tans[3] = t
        Matrix.frustumM(proj, 0, l * NEAR, r * NEAR, b * NEAR, t * NEAR, NEAR, 50f)
        Matrix.transposeM(view4, 0, head, 0)
        Matrix.translateM(view4, 0, -room.position[0], -room.position[1], -room.position[2])
        val shift = FloatArray(16)
        Matrix.setIdentityM(shift, 0)
        shift[12] = -eyeX
        val eyeView = FloatArray(16)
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
        if (!prefs.demo || !started) return stopDemo()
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

        // At the center, 1 = the screen's native resolution.
        val quality = MAX_QUALITY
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
