package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class RecentMonitorsTest {
    @Test fun togglesLastTwoAndMaintainsThird() {
        val a=Any();val b=Any();val c=Any();val m=RecentMonitors<Any>()
        val live=listOf(a,b,c)
        m.touch(a);m.touch(b);m.touch(c)
        assertEquals(listOf(c,b,a),m.ordered(live))
        assertSame(b,m.previous(c,live){true})
        m.touch(b)
        assertSame(c,m.previous(b,live){true})
        assertEquals(listOf(b,c,a),m.ordered(live))
    }
    @Test fun skipsMinimizedAndClosed() {
        val a=Any();val b=Any();val c=Any();val m=RecentMonitors<Any>()
        m.touch(a);m.touch(b);m.touch(c)
        assertSame(a,m.previous(c,listOf(a,b,c)){it!==b})
        assertNull(m.previous(c,listOf(c)){true})
        assertEquals(listOf(c),m.ordered(listOf(c)))
    }
    @Test fun reusedSlotDoesNotInheritOldHistory() {
        data class W(val slot:Int)
        val old=W(1);val replacement=W(1);val active=W(2)
        val m=RecentMonitors<W>()
        m.touch(old);m.touch(active);m.remove(old)
        assertSame(replacement,m.previous(active,listOf(active,replacement)){true})
        assertSame(replacement,m.ordered(listOf(active,replacement))[1])
    }
}
