package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9ExpressionTest {
    @Test fun onlyKnownGestures(){
        assertEquals("success",V9Conversation.gesture("happy").first())
        assertEquals("wave",V9Conversation.gesture("greeting").first())
        assertTrue(V9Conversation.gesture("execute_shell").isEmpty())
        assertTrue(V9Conversation.gesture("neutral").isEmpty())
    }
    @Test fun speechAndThinkingUseExistingClips(){
        assertEquals("talk",V9Conversation.clip(V9Conversation.State.SPEAKING))
        assertEquals("think",V9Conversation.clip(V9Conversation.State.THINKING))
        assertNull(V9Conversation.clip(V9Conversation.State.IDLE))
    }
}
