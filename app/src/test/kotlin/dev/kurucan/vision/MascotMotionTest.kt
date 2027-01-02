package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class MascotMotionTest {
    @Test fun allFramesBoundedAndReturnToRest() {
        for(c in MascotMotion.Clip.entries) {
            assertEquals(0,MascotMotion.frame(c,0))
            assertEquals(7,MascotMotion.frame(c,c.stepMs*7))
            assertEquals(0,MascotMotion.frame(c,MascotMotion.duration(c)))
            for(t in 0..MascotMotion.duration(c) step 17) assertTrue(MascotMotion.frame(c,t) in 0..7)
        }
    }
    @Test fun sittingHoldsThenReverses() {
        val c=MascotMotion.Clip.SIT
        assertEquals(7,MascotMotion.frame(c,c.stepMs*8+100))
        assertEquals(6,MascotMotion.frame(c,c.stepMs*8+c.holdMs))
    }
}
