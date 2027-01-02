package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class AdaptiveChromeTest {
    @Test fun narrowAndWideLayouts() {
        assertTrue(AdaptiveChrome.compact(.6f))
        assertFalse(AdaptiveChrome.compact(.94f))
        assertFalse(AdaptiveChrome.compact(1.5f))
        assertEquals(.48f,AdaptiveChrome.toolbarWidth(.6f),0f)
        assertEquals(WindowChrome.TOOLBAR_W,AdaptiveChrome.toolbarWidth(1.5f),0f)
    }
    @Test fun compactTargetsFitWithoutShrinking() {
        val xs=(0..2).map(AdaptiveChrome::compactX)
        assertTrue(xs.zipWithNext().all{(a,b)->b-a>.105f})
        assertTrue(xs.all{kotlin.math.abs(it)+.105f/2<AdaptiveChrome.COMPACT_W/2})
    }
    @Test fun footprintReservesChromeAndContent() {
        for(w in listOf(.3f,.6f,.94f,1.8f)) {
            val footprint=AdaptiveChrome.footprintWidth(w)
            assertTrue(footprint>=w+.37f)
            assertTrue(footprint>=WindowChrome.titleWidth(w))
            assertTrue(footprint>=AdaptiveChrome.toolbarWidth(w))
        }
    }
}
