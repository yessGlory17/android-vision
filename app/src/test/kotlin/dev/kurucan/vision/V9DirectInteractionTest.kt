package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class V9DirectInteractionTest{
    @Test fun singleTapOpensMenuAfterWindow(){
        val d=V9DirectInteraction()
        assertEquals(V9DirectInteraction.Action.NONE,d.tap(1000L,0f,0f))
        assertEquals(V9DirectInteraction.Action.NONE,d.tick(1279L,true))
        assertEquals(V9DirectInteraction.Action.MENU,d.tick(1280L,true))
        assertEquals(V9DirectInteraction.Action.NONE,d.tick(1400L,true))
    }
    @Test fun doubleTapAndDragCancellation(){
        val d=V9DirectInteraction()
        d.tap(1000L,0f,0f)
        assertEquals(V9DirectInteraction.Action.AFFECTION,d.tap(1200L,.05f,.05f))
        assertEquals(V9DirectInteraction.Action.NONE,d.tick(1500L,true))
        d.tap(2000L,0f,0f);d.cancel()
        assertEquals(V9DirectInteraction.Action.NONE,d.tick(2400L,true))
        assertEquals("heart",d.affection(setOf("heart","hug")))
        assertEquals("hug",d.affection(setOf("heart","hug")))
    }
}
