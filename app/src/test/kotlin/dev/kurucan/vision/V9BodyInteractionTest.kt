package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class V9BodyInteractionTest{
    @Test fun idleZonesSelectDistinctGestures(){
        val d=V9DirectInteraction()
        val ids=setOf("shy","wave","heart","hug")
        assertEquals("shy",d.reaction(d.zone(0f,.34f),ids))
        assertEquals("wave",d.reaction(d.zone(.28f,-.05f),ids))
        assertEquals("heart",d.reaction(d.zone(0f,.02f),ids))
        assertEquals(V9DirectInteraction.Zone.OTHER,d.zone(0f,-.4f))
        assertEquals(d.zone(.28f,-.05f),d.zone(-.28f,-.05f,true))
    }
    @Test fun secondPressDoesNotConsumePendingMenu(){
        val d=V9DirectInteraction()
        d.tap(1000L,0f,0f)
        assertEquals(V9DirectInteraction.Action.NONE,d.tick(1300L,true,true))
        assertEquals(V9DirectInteraction.Action.MENU,d.tick(1301L,true))
    }
}
