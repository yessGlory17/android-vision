package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class WindowHealthTest {
    @Test fun doesNotCloseOnTransientEmpty() {
        val h = WindowHealth()
        assertFalse(h.observe(0, 20000L, true))
        assertFalse(h.observe(0, 21000L, true))
        assertFalse(h.observe(1, 22000L, true))
        assertFalse(h.observe(0, 23000L, true))
        assertFalse(h.observe(0, 24000L, true))
        assertTrue(h.observe(0, 25000L, true))
    }
    @Test fun graceAndUnknownReset() {
        val h = WindowHealth()
        repeat(8) { assertFalse(h.observe(0, 11000L, false)) }
        assertFalse(h.observe(0, 12000L, false))
        assertFalse(h.observe(null, 13000L, false))
        assertFalse(h.observe(0, 14000L, false))
        assertFalse(h.observe(-1, 15000L, false))
        assertFalse(h.observe(0, 16000L, false))
        assertFalse(h.observe(0, 17000L, false))
        assertTrue(h.observe(0, 18000L, false))
    }
}
