package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class MonitorKeysTest {
    @Test fun stableSlots() {
        assertEquals(1,MonitorSlots.next(emptyList()))
        assertEquals(2,MonitorSlots.next(listOf(1,3)))
        assertEquals(0,MonitorSlots.next(listOf(1,2,3)))
    }
    @Test fun keyUpReturnsToOriginalOwnerAndRepeatCannotRetarget() {
        val a=Any(); val b=Any(); val keys=KeyOwners<Any>()
        assertSame(a,keys.down(1,30,0,a))
        assertSame(a,keys.down(1,30,1,b))
        assertSame(a,keys.up(1,30))
        assertNull(keys.up(1,30))
        assertNull(keys.down(1,30,1,b))
    }
    @Test fun releasingOneWindowDoesNotAffectAnother() {
        val a=Any(); val b=Any(); val keys=KeyOwners<Any>()
        keys.down(1,30,0,a); keys.down(2,30,0,b)
        val released=mutableListOf<Int>()
        keys.release(a) { owner,code -> assertSame(a,owner); released.add(code) }
        assertEquals(listOf(30),released)
        assertNull(keys.up(1,30)); assertSame(b,keys.up(2,30))
    }
    @Test fun keyboardIsOrderedBetweenMouseEdges() {
        val q=MouseFrameQueue()
        val down=MousePacket(20f,20f,false,false,1,100,100,true)
        val key=MousePacket.keyboard(KeyboardPacket(2,0,30,0,0))
        val up=down.copy(buttons=0)
        q.offer(down);q.offer(key);q.offer(up)
        assertEquals(listOf(down,key,up),q.drain())
    }
}
