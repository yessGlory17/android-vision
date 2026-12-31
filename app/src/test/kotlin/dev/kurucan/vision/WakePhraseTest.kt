package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class WakePhraseTest {
    @Test fun explicitWakeOnly() {
        assertTrue(WakePhrase.matches("Ei, Link!"))
        assertTrue(WakePhrase.matches("Hey Link"))
        assertFalse(WakePhrase.matches("Não diga ei link"))
        assertFalse(WakePhrase.matches("Ei Link abrir Chrome"))
        assertFalse(WakePhrase.matches("link"))
    }
    @Test fun boundedSession() {
        assertEquals(60_000L, WakePhrase.SESSION_MS)
        assertEquals(4, WakePhrase.MAX_ATTEMPTS)
    }
}
