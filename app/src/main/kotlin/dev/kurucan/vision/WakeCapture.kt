package dev.kurucan.vision

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

/** One bounded local microphone capture. Stops before delivering a feature/match callback.
 * No audio is saved or transmitted. */
class WakeCapture(private val main: Handler) {
    companion object { private val microphoneBusy = AtomicBoolean(false) }
    private val cancelled = AtomicBoolean(false)
    fun cancel() { cancelled.set(true) }

    data class Stats(val candidates: Int, val rejected: Int, val bestScore: Double?, val elapsedMs: Long)
    @Volatile var stats = Stats(0, 0, null, 0)
        private set

    @SuppressLint("MissingPermission")
    fun start(timeoutMs: Long, templates: List<Array<FloatArray>>?, sensitivity: Int = 1, complete: (Array<FloatArray>?, String) -> Unit) {
        if (!microphoneBusy.compareAndSet(false, true)) {
            main.post { if (!cancelled.get()) complete(null, "Microfone ocupado") }
            return
        }
        Thread {
            var record: AudioRecord? = null
            var result: Array<FloatArray>? = null
            var message = "Nenhuma frase detectada"
            var candidates = 0
            var rejected = 0
            var best: Double? = null
            val startedAt = SystemClock.elapsedRealtime()
            try {
                val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                require(min > 0)
                val r = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 6400))
                record = r
                require(r.state == AudioRecord.STATE_INITIALIZED)
                r.startRecording()
                require(r.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                val deadline = SystemClock.elapsedRealtime() + timeoutMs.coerceIn(1000L, 120_000L)
                val threshold = templates?.let(WakeFeatures::threshold)?.let { WakeCalibration.limit(it, sensitivity) }
                if (templates != null && threshold == null) error("Perfil inválido")
                val frame = ShortArray(320)
                val segment = ArrayList<ShortArray>()
                var filled = 0
                var voiced = 0
                var silence = 0
                var noise = 0.003
                while (!cancelled.get() && SystemClock.elapsedRealtime() < deadline) {
                    val n = r.read(frame, filled, frame.size - filled, AudioRecord.READ_NON_BLOCKING)
                    if (n < 0) error("Falha na leitura do microfone")
                    if (n == 0) { Thread.sleep(8); continue }
                    filled += n
                    if (filled != frame.size) continue
                    filled = 0
                    val rms = sqrt(frame.sumOf { (it.toDouble() / 32768).let { v -> v * v } } / frame.size)
                    val voice = rms > (noise * 3.0).coerceIn(0.008, 0.045)
                    if (!voice && segment.isEmpty()) noise = 0.95 * noise + 0.05 * rms
                    if (voice || segment.isNotEmpty()) {
                        segment.add(frame.copyOf())
                        if (voice) { voiced++; silence = 0 } else silence++
                        if (silence >= 12 || segment.size >= 118) {
                            if (voiced >= 17 && segment.size < 118) {
                                val frames = segment.dropLast((silence - 3).coerceAtLeast(0))
                                val pcm = ShortArray(frames.size * 320)
                                frames.forEachIndexed { i, f -> f.copyInto(pcm, i * 320) }
                                val candidate = WakeFeatures.extract(pcm)
                                pcm.fill(0)
                                if (candidate != null) {
                                    candidates++
                                    val score = templates?.let { WakeFeatures.score(candidate, it) }
                                    if (score != null && score.isFinite()) best = minOf(best ?: score, score)
                                    if (templates == null || (score != null && score <= threshold!!)) {
                                        result = candidate; message = "Frase detectada"; break
                                    }
                                    rejected++
                                }
                            }
                            segment.forEach { it.fill(0) }
                            segment.clear(); voiced = 0; silence = 0
                        }
                    }
                }
                frame.fill(0); segment.forEach { it.fill(0) }
            } catch (_: Exception) { message = "Microfone ou detector indisponível" }
            finally {
                record?.let { runCatching { it.stop() }; runCatching { it.release() } }
                stats = Stats(candidates, rejected, best, SystemClock.elapsedRealtime() - startedAt)
                microphoneBusy.set(false)
                main.post { if (!cancelled.get()) complete(result, message) }
            }
        }.apply { name = "LinkWakeCapture"; start() }
    }
}
