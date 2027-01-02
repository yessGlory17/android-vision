package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class MouseFrameQueueTest {
    private fun p(x:Float, buttons:Int=0, move:Boolean=true, relative:Boolean=false, scroll:Float=0f) =
        MousePacket(x,100f,relative,move,buttons,2340,1080,true,scrollV=scroll)
    @Test fun hoverFloodKeepsFirstLastAndClickOrder() {
        val q=MouseFrameQueue()
        repeat(2000) { q.offer(p(it.toFloat())) }
        q.offer(p(1999f,1,false)); q.offer(p(1999f,0,false))
        val events=q.drain()
        assertEquals(4,events.size)
        assertEquals(0f,events[0].x,0f); assertEquals(1999f,events[1].x,0f)
        assertEquals(1,events[2].buttons); assertEquals(0,events[3].buttons)
        assertTrue(q.drain().isEmpty())
    }
    @Test fun dragScrollAndRelativeSamplesAreNotCollapsed() {
        val q=MouseFrameQueue()
        val input=listOf(p(100f,1,false),p(101f,1),p(110f,1),p(110f,0,false),
            p(0f,scroll=1f,move=false),p(1f,relative=true),p(-2f,relative=true),p(130f),p(131f))
        input.forEach(q::offer)
        assertEquals(input,q.drain())
    }
    @Test fun overflowCancelsAndSuppressesHeldButtonUntilRelease() {
        val q=MouseFrameQueue(4)
        q.offer(p(0f,1,false)); repeat(8) { q.offer(p(it.toFloat(),1)) }
        assertTrue(q.drain().single().cancel)
        q.offer(p(10f,1)); q.offer(p(10f,0,false))
        assertTrue(q.drain().isEmpty())
        q.offer(p(11f)); q.offer(p(11f,1,false)); q.offer(p(11f,0,false))
        assertEquals(3,q.drain().size)
    }
    @Test fun keyboardOverflowCannotRecreateHeldMousePress() {
        val q=MouseFrameQueue(3)
        q.offer(p(0f,1,false)); q.drain()
        repeat(4) { q.offer(MousePacket.keyboard(KeyboardPacket(2,0,30,0,0))) }
        assertTrue(q.drain().single().cancel)
        q.offer(p(10f,1));q.offer(p(11f,0,false))
        assertTrue(q.drain().isEmpty())
        q.offer(p(12f,1,false));q.offer(p(12f,0,false))
        assertEquals(2,q.drain().size)
    }
    @Test fun resetWhileHeldSuppressesUntilPhysicalRelease() {
        val q=MouseFrameQueue()
        q.offer(p(0f,1,false));q.drain();q.reset()
        q.offer(p(2f,1));q.offer(p(3f,0,false))
        assertTrue(q.drain().single().cancel)
        q.offer(p(4f,1,false));q.offer(p(4f,0,false))
        assertEquals(2,q.drain().size)
    }
    @Test fun focusLossDiscardsPendingClick() {
        val q=MouseFrameQueue()
        q.offer(p(0f,1,false)); q.offer(p(0f,0,false))
        q.reset()
        assertTrue(q.drain().single().cancel)
    }
}
