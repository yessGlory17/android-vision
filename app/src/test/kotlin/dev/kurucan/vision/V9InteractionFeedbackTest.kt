package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class V9InteractionFeedbackTest{
    @Test fun feedbackFollowsIdleZonesAndNeverGuessesMovingHands(){
        val z=V9DirectInteraction.Zone.FACE
        assertEquals(V9InteractionFeedback.Target.FACE,V9InteractionFeedback.target(true,true,false,true,z))
        assertEquals(V9InteractionFeedback.Target.MENU,V9InteractionFeedback.target(true,true,false,false,z))
        assertEquals(V9InteractionFeedback.Target.MOVE,V9InteractionFeedback.target(true,false,true,false,z))
        assertEquals(V9InteractionFeedback.Target.NONE,V9InteractionFeedback.target(false,true,true,true,z))
        assertEquals(V9InteractionFeedback.Target.NONE,V9InteractionFeedback.target(true,false,false,true,z))
    }
}
