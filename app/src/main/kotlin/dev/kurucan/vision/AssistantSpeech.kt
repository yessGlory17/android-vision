package dev.kurucan.vision

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** Foreground-only playback. Uses only voices advertised as offline by the installed TTS engine.
 * All public methods are called on the main thread. */
class AssistantSpeech(context: Context, private val communication: Boolean = false, private val feedback: (String) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var ready = false
    private var closed = false
    private var initializationFailed = false
    val isReady get() = ready && !closed
    private var serial = 0L
    private var currentId: String? = null
    private var completion: (() -> Unit)? = null

    private fun finish(id: String?) {
        if (id == null || id != currentId) return
        currentId = null
        val callback = completion
        completion = null
        callback?.invoke()
    }

    init {
        engine = runCatching {
            TextToSpeech(context.applicationContext) { status ->
                main.post {
                    if (!closed) {
                        ready = status == TextToSpeech.SUCCESS
                        initializationFailed = !ready
                        if (ready) {
                            engine?.setAudioAttributes(AudioAttributes.Builder()
                                .setUsage(if (communication) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                            engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) = Unit
                                override fun onDone(utteranceId: String?) { main.post { finish(utteranceId) } }
                                override fun onError(utteranceId: String?) { main.post { finish(utteranceId) } }
                            })
                        }
                    }
                }
            }
        }.getOrElse { initializationFailed = true; null }
    }

    fun speak(raw: String, ratePercent: Int, onFinished: (() -> Unit)? = null) {
        stop()
        if (closed) { onFinished?.invoke(); return }
        if (!ready) {
            feedback(if (initializationFailed) "Motor de voz indisponível" else "Motor de voz iniciando. Tente reproduzir novamente")
            onFinished?.invoke()
            return
        }
        val tts = engine ?: run { onFinished?.invoke(); return }
        val text = raw.trim().take(minOf(2200, TextToSpeech.getMaxSpeechInputLength()))
        if (text.isEmpty()) { onFinished?.invoke(); return }
        try {
            val voice = tts.voices.orEmpty()
                .filter { !it.isNetworkConnectionRequired && it.locale.language == "pt" &&
                    !it.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
                .sortedWith(compareByDescending<android.speech.tts.Voice> { it.locale.country == "BR" }
                    .thenByDescending { it.quality }).firstOrNull()
            if (voice == null || tts.setVoice(voice) != TextToSpeech.SUCCESS) {
                feedback("Instale uma voz portuguesa offline nos ajustes de síntese de voz do Android")
                onFinished?.invoke()
                return
            }
            tts.setSpeechRate(ratePercent.coerceIn(75, 125) / 100f)
            val id = "cosmodex-" + (++serial)
            currentId = id
            completion = onFinished
            if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.ERROR) {
                feedback("Não foi possível reproduzir a resposta")
                finish(id)
            }
        } catch (_: Exception) {
            feedback("Voz indisponível. Confira os ajustes de síntese de voz")
            if (currentId != null) finish(currentId) else onFinished?.invoke()
        }
    }

    fun stop() { currentId = null; completion = null; runCatching { engine?.stop() } }
    fun close() {
        closed = true
        stop()
        runCatching { engine?.shutdown() }
        engine = null
    }
}
