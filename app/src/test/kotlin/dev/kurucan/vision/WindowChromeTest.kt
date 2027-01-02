package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class WindowChromeTest {
    @Test fun cornerTargetNeverOverlapsContent() {
        for(w in listOf(.4f,.6f,1f,2f)) assertTrue(WindowChrome.cornerX(w)-WindowChrome.CORNER_SIZE/2-WindowChrome.CORNER_PAD>w/2)
    }
    @Test fun controlsFitAndDoNotOverlap() {
        val xs=(0..6).map(WindowChrome::controlX)
        assertTrue(xs.zipWithNext().all { (a,b) -> b-a>.105f })
        assertTrue(xs.all { kotlin.math.abs(it)+.105f/2<WindowChrome.TOOLBAR_W/2 })
    }
    @Test fun statePriorityAndColors() {
        assertEquals(WindowChrome.State.SNAP,WindowChrome.state(true,true,true,true))
        assertEquals(WindowChrome.State.MOVING,WindowChrome.state(true,true,true,false))
        assertEquals(WindowChrome.State.ACTIVE,WindowChrome.state(true,true,false,false))
        assertEquals(WindowChrome.State.GROUP,WindowChrome.state(false,true,false,false))
        for(state in WindowChrome.State.entries) {
            val c=FloatArray(4){1f};WindowChrome.titleColor(state,c)
            assertTrue(c.all{it in 0f..1f});WindowChrome.indicatorColor(state,c)
            assertTrue(c.all{it in 0f..1f})
        }
    }
}
