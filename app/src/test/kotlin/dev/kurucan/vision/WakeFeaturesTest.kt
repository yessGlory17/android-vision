package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class WakeFeaturesTest {
    private fun pattern(sign: Double) = Array(30) { i -> FloatArray(WakeFeatures.DIM) { k -> (sign * (1.0 + 0.1 * sin(i * 0.35 + k * 0.6))).toFloat() } }
    @Test fun identicalTemplatesMatchAndDifferentDoNot() {
        val p = pattern(1.0)
        val samples = listOf(p, p, p)
        val threshold = WakeFeatures.threshold(samples)!!
        assertEquals(0.0, WakeFeatures.distance(p, p), 1e-8)
        assertTrue(WakeFeatures.matches(p, samples, threshold))
        assertFalse(WakeFeatures.matches(pattern(-1.0), samples, threshold))
        assertNull(WakeFeatures.threshold(listOf(p)))
    }
    @Test fun rejectsSilenceAndTooShortCapture() {
        assertNull(WakeFeatures.extract(ShortArray(100)))
        assertNull(WakeFeatures.extract(ShortArray(16000)))
    }
}
