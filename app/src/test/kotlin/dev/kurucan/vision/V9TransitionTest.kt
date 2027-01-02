package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class V9TransitionTest{
    @Test fun clipBoundarySmoothsAndReleases(){
        val t=V9Transition()
        t.start(42,true,"wave","idle")
        assertTrue(t.active);assertTrue(t.mirrored);assertEquals(0f,t.mix,.001f)
        t.tick(50f);assertEquals(.5f,t.mix,.001f)
        t.tick(50f);assertFalse(t.active);assertEquals(0,t.previous)
    }
    @Test fun sameClipAndInvalidFrameDoNotBlend(){
        val t=V9Transition()
        t.start(42,false,"walk","walk");assertFalse(t.active)
        t.start(0,false,"idle","wave");assertFalse(t.active)
    }
}
