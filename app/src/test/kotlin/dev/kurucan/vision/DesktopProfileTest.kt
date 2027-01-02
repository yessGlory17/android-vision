package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class DesktopProfileTest {
    @Test fun android16Decorations() {
        val flags=DesktopProfile.flags(36)
        assertTrue(flags and (1 shl 9) != 0)
        assertTrue(flags and (1 shl 10) != 0)
        assertTrue(flags and (1 shl 8) != 0)
        assertEquals(0, flags and (1 shl 12))
        assertEquals(0, flags and (1 shl 17))
        assertTrue(DesktopProfile.supported(36))
        assertFalse(DesktopProfile.supported(35))
    }
    @Test fun android17ContentModeSwitch() {
        val flags=DesktopProfile.flags(37)
        assertTrue(flags and (1 shl 17) != 0)
        assertEquals(0, flags and (1 shl 9))
        assertEquals(0, flags and (1 shl 3))
        assertEquals(0, flags and (1 shl 12))
    }
}
