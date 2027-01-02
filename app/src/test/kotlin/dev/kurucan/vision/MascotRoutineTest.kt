package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class MascotRoutineTest {
    @Test fun onlyEligibleTimeCountsAndNoRepeatedEvent() {
        val r=MascotRoutine()
        repeat(300){assertNull(r.tick(100,false){true})}
        repeat(179){assertNull(r.tick(100,true){true})}
        assertEquals(MascotMotion.Clip.WALK,r.tick(100,true){true})
        assertNull(r.tick(100,true){true})
    }
    @Test fun skipsUnavailableOrUnsafeClips() {
        val r=MascotRoutine()
        repeat(179){r.tick(100,true){false}}
        assertEquals(MascotMotion.Clip.FLOOR_SIT,r.tick(100,true){it==MascotMotion.Clip.FLOOR_SIT})
    }
    @Test fun pathClearanceDistinguishesParallelAndCrossing() {
        assertFalse(MascotRoutine.crosses(-2f,.65f,2f,.65f,1.1f,.36f))
        assertTrue(MascotRoutine.crosses(0f,-2f,0f,2f,1.1f,.36f))
        assertFalse(MascotRoutine.crosses(2f,-2f,2f,2f,1.1f,.36f))
    }
    @Test fun restHoldsFinalSeatedFrameThenReturns() {
        val c=MascotMotion.Clip.FLOOR_SIT
        val start=c.stepMs*8+c.holdMs
        assertEquals(7,MascotRoutine.frame(c,start+5000,true))
        assertEquals(0,MascotRoutine.frame(c,MascotRoutine.duration(c,true),true))
        assertEquals(MascotMotion.duration(c)+12000,MascotRoutine.duration(c,true))
    }
}
