package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9ConversationDanceTest {
    private fun actor()=V9Behavior(listOf(V9Clip("idle","Idle","Base","loop","full",8f),V9Clip("talk","Talk","Base","loop","full",8f),V9Clip("dance","Dance","Danças HD","loop","full",8f)).associateBy{it.id})
    @Test fun danceResumesAfterSpeech(){
        val a=actor();assertTrue(a.startDanceLoop(emptyList()))
        a.tick(100f,true,true,true,emptyList());assertEquals("dance",a.key)
        a.conversation(V9Conversation.State.SPEAKING,emptyList())
        assertEquals("talk",a.key);assertFalse(a.danceLoop)
        a.conversation(V9Conversation.State.IDLE,emptyList())
        a.tick(100f,true,true,true,emptyList());assertTrue(a.danceLoop);assertEquals("dance",a.key)
    }
    @Test fun stopPreventsResume(){
        val a=actor();a.startDanceLoop(emptyList());a.conversation(V9Conversation.State.SPEAKING,emptyList());a.stopDanceLoop();a.conversation(V9Conversation.State.IDLE,emptyList());assertFalse(a.danceLoop)
    }
}
