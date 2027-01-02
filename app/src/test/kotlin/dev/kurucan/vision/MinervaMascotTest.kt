package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class MinervaMascotTest {
    @Test fun mascotNeverCompetesWithFocusedOrModalUi() {
        assertTrue(MinervaMascot.visible(true,true,false,false,false,false,false))
        assertFalse(MinervaMascot.visible(true,true,false,false,false,true,false))
        assertFalse(MinervaMascot.visible(true,true,false,false,false,false,true))
        assertFalse(MinervaMascot.visible(true,false,false,false,false,false,false))
        assertFalse(MinervaMascot.visible(false,true,false,false,false,false,false))
    }
}
