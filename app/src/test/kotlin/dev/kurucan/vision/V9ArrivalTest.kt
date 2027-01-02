package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9ArrivalTest {
    @Test fun acknowledgementOnce(){val a=V9Arrival();a.summon();assertTrue(a.arrived(false,true));assertFalse(a.arrived(false,true))}
    @Test fun respectsRestAndCancellation(){val a=V9Arrival();a.summon();assertFalse(a.arrived(true,true));a.summon();a.cancel();assertFalse(a.arrived(false,true));a.summon();assertFalse(a.arrived(false,false))}
}
