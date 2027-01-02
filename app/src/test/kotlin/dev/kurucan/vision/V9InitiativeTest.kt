package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*

class V9InitiativeTest {
    @Test fun disabledAndBusyNeverSpeak(){
        val x=V9Initiative()
        assertNull(x.tick(0,false,true,false,true))
        assertNull(x.tick(1000,true,false,false,true))
        assertNull(x.tick(20000,true,false,false,true))
        assertEquals(V9Initiative.Event.ARRIVAL,x.tick(21000,true,true,false,true))
    }
    @Test fun musicRespectsCooldownAndDoesNotRepeat(){
        val x=V9Initiative()
        x.tick(0,true,true,false,false)
        assertEquals(V9Initiative.Event.ARRIVAL,x.tick(8000,true,true,false,false))
        assertNull(x.tick(10000,true,true,true,false))
        assertEquals(V9Initiative.Event.MUSIC,x.tick(128000,true,true,true,false))
        assertNull(x.tick(300000,true,true,true,false))
    }
    @Test fun quietIsOncePerIdlePeriod(){
        val x=V9Initiative()
        x.tick(0,true,true,false,true)
        x.tick(8000,true,true,false,true)
        assertEquals(V9Initiative.Event.QUIET,x.tick(180000,true,true,false,true))
        assertNull(x.tick(360000,true,true,false,true))
        x.tick(361000,true,true,false,false)
        x.tick(362000,true,true,false,true)
        assertEquals(V9Initiative.Event.QUIET,x.tick(542000,true,true,false,true))
    }
}
