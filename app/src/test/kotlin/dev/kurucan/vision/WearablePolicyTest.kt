package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class WearablePolicyTest {
    @Test fun boundedTurnsAndTime() {
        assertEquals(90_000L, WearablePolicy.duration(1))
        assertEquals(180_000L, WearablePolicy.duration(3))
        assertTrue(WearablePolicy.canContinue(1, 3, 20_000L, 180_000L))
        assertFalse(WearablePolicy.canContinue(1, 1, 20_000L, 90_000L))
        assertFalse(WearablePolicy.canContinue(3, 9, 20_000L, 180_000L))
        assertFalse(WearablePolicy.canContinue(2, 3, 170_000L, 180_000L))
    }
}
