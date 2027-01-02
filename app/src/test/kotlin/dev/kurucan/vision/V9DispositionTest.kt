package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class V9DispositionTest{
    @Test fun fatigueAndRecoveryHaveHysteresis(){
        val d=V9Disposition()
        repeat(900){d.tick(100f,true,false,false)}
        assertEquals(V9Disposition.Mood.RESTING,d.mood)
        assertTrue(d.weight("sit_floor")>d.weight("walk"))
        repeat(300){d.tick(100f,false,true,false)}
        assertEquals(V9Disposition.Mood.CALM,d.mood)
        assertTrue(d.energy in 0f..100f)
    }
    @Test fun musicEncouragesPlayfulness(){
        val d=V9Disposition()
        repeat(60){d.tick(100f,false,false,true)}
        assertEquals(V9Disposition.Mood.PLAYFUL,d.mood)
        assertTrue(d.weight("wave")>d.weight("sleep"))
    }
}
