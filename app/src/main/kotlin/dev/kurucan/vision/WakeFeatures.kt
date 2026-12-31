package dev.kurucan.vision

import kotlin.math.*

/** Small speaker-dependent template matcher, not a neural KWS or speaker authenticator.
 * 16 kHz, 25 ms Hamming frames, 20 ms hop, 16 mel bands, 12 cepstral coefficients. */
object WakeFeatures {
    const val DIM = 12
    private const val FFT = 512
    private const val FRAME = 400
    private const val HOP = 320
    private const val BANDS = 16
    private val twiddleCos = DoubleArray(FFT / 2) { cos(-2 * PI * it / FFT) }
    private val twiddleSin = DoubleArray(FFT / 2) { sin(-2 * PI * it / FFT) }
    private val window = DoubleArray(FRAME) { 0.54 - 0.46 * cos(2 * PI * it / (FRAME - 1)) }
    private fun mel(hz: Double) = 2595 * log10(1 + hz / 700)
    private fun hz(m: Double) = 700 * (10.0.pow(m / 2595) - 1)
    private val bins = IntArray(BANDS + 2) {
        ((FFT + 1) * hz(mel(150.0) + it * (mel(7600.0) - mel(150.0)) / (BANDS + 1)) / 16000).toInt().coerceIn(0, FFT / 2)
    }
    private val dct = Array(DIM) { k -> DoubleArray(BANDS) { j -> cos(PI * (k + 1) * (j + 0.5) / BANDS) / sqrt(BANDS.toDouble()) } }

    fun extract(pcm: ShortArray): Array<FloatArray>? {
        if (pcm.size !in 5600..38400) return null
        val count = (pcm.size - FRAME) / HOP + 1
        val result = Array(count) { FloatArray(DIM) }
        val re = DoubleArray(FFT); val im = DoubleArray(FFT)
        for (i in 0 until count) {
            re.fill(0.0); im.fill(0.0)
            val offset = i * HOP
            for (j in 0 until FRAME) {
                val at = offset + j
                val before = if (at > 0) pcm[at - 1].toDouble() else 0.0
                re[j] = (pcm[at] - 0.97 * before) * window[j] / 32768
            }
            fft(re, im)
            val logs = DoubleArray(BANDS)
            for (b in 0 until BANDS) {
                val left = bins[b]; val mid = bins[b + 1]; val right = bins[b + 2]
                var e = 0.0
                for (j in left..right) {
                    val weight = if (j <= mid) (j - left).toDouble() / max(1, mid - left)
                        else (right - j).toDouble() / max(1, right - mid)
                    e += weight * (re[j] * re[j] + im[j] * im[j])
                }
                logs[b] = ln(e + 1e-9)
            }
            for (k in 0 until DIM) result[i][k] = logs.indices.sumOf { logs[it] * dct[k][it] }.toFloat()
        }
        for (k in 0 until DIM) {
            val mean = result.sumOf { it[k].toDouble() } / count
            for (row in result) row[k] = (row[k] - mean).toFloat()
        }
        val rms = sqrt(result.sumOf { row -> row.sumOf { it.toDouble() * it } } / (count * DIM))
        if (rms < 0.08 || !rms.isFinite()) return null
        for (row in result) for (k in row.indices) row[k] = (row[k] / rms).toFloat()
        return result
    }

    private fun fft(re: DoubleArray, im: DoubleArray) {
        var j = 0
        for (i in 1 until FFT) {
            var bit = FFT shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) { val t = re[i]; re[i] = re[j]; re[j] = t }
        }
        var len = 2
        while (len <= FFT) {
            for (base in 0 until FFT step len) for (k in 0 until len / 2) {
                val u = base + k; val v = u + len / 2
                val index = k * FFT / len
                val c = twiddleCos[index]; val s = twiddleSin[index]
                val r = re[v] * c - im[v] * s
                val m = re[v] * s + im[v] * c
                re[v] = re[u] - r; im[v] = im[u] - m
                re[u] += r; im[u] += m
            }
            len *= 2
        }
    }

    /** Banded dynamic time warping. Normalized by combined sequence length. */
    fun distance(a: Array<FloatArray>, b: Array<FloatArray>): Double {
        if (a.isEmpty() || b.isEmpty() || a.size.toDouble() / b.size !in 0.6..1.67) return Double.POSITIVE_INFINITY
        var previous = DoubleArray(b.size + 1) { Double.POSITIVE_INFINITY }
        previous[0] = 0.0
        for (i in 1..a.size) {
            val current = DoubleArray(b.size + 1) { Double.POSITIVE_INFINITY }
            val center = i * b.size.toDouble() / a.size
            for (j in max(1, (center - 12).toInt())..min(b.size, (center + 12).toInt())) {
                val cost = sqrt((0 until DIM).sumOf { k -> (a[i-1][k] - b[j-1][k]).toDouble().pow(2) } / DIM)
                current[j] = cost + min(previous[j-1], min(previous[j] + 0.12, current[j-1] + 0.12))
            }
            previous = current
        }
        return previous[b.size] / ((a.size + b.size) / 2.0)
    }

    fun threshold(samples: List<Array<FloatArray>>): Double? {
        if (samples.size != 3) return null
        val pairs = listOf(distance(samples[0], samples[1]), distance(samples[0], samples[2]), distance(samples[1], samples[2])).sorted()
        if (!pairs.last().isFinite() || pairs.last() > 0.94) return null
        return (pairs[1] * 1.22 + 0.08).coerceIn(0.48, 0.88)
    }

    // Middle distance = at least two of three templates must agree.
    fun score(candidate: Array<FloatArray>, samples: List<Array<FloatArray>>): Double =
        if (samples.size == 3) samples.map { distance(candidate, it) }.sorted()[1] else Double.POSITIVE_INFINITY

    fun matches(candidate: Array<FloatArray>, samples: List<Array<FloatArray>>, threshold: Double): Boolean =
        score(candidate, samples) <= threshold
}
