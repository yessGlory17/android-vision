package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class V9ConversationTest {
    @Test fun speakingUsesTalkAndIdleDoesNot(){
        assertEquals("talk",V9Conversation.clip(V9Conversation.State.SPEAKING))
        assertEquals("think",V9Conversation.clip(V9Conversation.State.THINKING))
        assertNull(V9Conversation.clip(V9Conversation.State.IDLE))
    }
    @Test fun conversationRespectsManualAndEnds(){
        val clips=listOf("idle","think","talk","wave").associateWith{V9Clip(it,it,"Base","loop","full",4f)}
        val b=V9Behavior(clips)
        b.conversation(V9Conversation.State.SPEAKING,emptyList())
        assertEquals("talk",b.key)
        repeat(100){b.tick(100f,true,true,true,emptyList())}
        assertEquals("talk",b.key)
        b.conversation(V9Conversation.State.IDLE,emptyList())
        assertEquals("idle",b.key)
        b.play("wave",false,emptyList())
        b.conversation(V9Conversation.State.SPEAKING,emptyList())
        assertEquals("wave",b.key)
    }
}
