package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class WakeCalibrationTest {
    @Test fun orderedThresholdsAndBoundedWait() {
        assertTrue(WakeCalibration.limit(.65, 0) < WakeCalibration.limit(.65, 1))
        assertTrue(WakeCalibration.limit(.65, 1) < WakeCalibration.limit(.65, 2))
        assertEquals(.94, WakeCalibration.limit(.88, 2), 0.00001)
        assertEquals(72_000L, WakeCalibration.waitMs(90_000))
        assertEquals(120_000L, WakeCalibration.waitMs(300_000))
        assertEquals(0L, WakeCalibration.waitMs(10_000))
    }
    @Test fun countsExpectedAndFalseTriggers() {
        val results = WakeCalibration.Results()
        results.add(true, true); results.add(true, false)
        results.add(false, true); results.add(false, false)
        assertEquals(2, results.positives)
        assertEquals(2, results.negatives)
        assertEquals(1, results.hits)
        assertEquals(1, results.falseTriggers)
        results.clear()
        assertEquals(0, results.positives)
    }
}
