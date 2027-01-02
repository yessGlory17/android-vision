package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9RestConversationTest {
    private fun actor()=V9Behavior(listOf("idle","talk","think","sit_floor").associateWith{V9Clip(it,it,"Base","once","full",8f)})
    @Test fun dialogueInterruptsAutonomousRest(){
        val a=actor()
        repeat(1000){a.disposition.tick(100f,true,false,false)}
        repeat(12){a.tick(100f,true,true,true,emptyList())}
        assertEquals(V9Behavior.Phase.HOLD,a.phase)
        repeat(20){a.conversation(V9Conversation.State.SPEAKING,emptyList());a.tick(100f,true,true,false,emptyList())}
        assertEquals("talk",a.key)
    }
    @Test fun manualSeatIsProtected(){
        val a=actor();a.play("sit_floor",false,emptyList())
        repeat(12){a.tick(100f,true,true,false,emptyList())}
        a.conversation(V9Conversation.State.SPEAKING,emptyList())
        assertEquals(V9Behavior.Phase.HOLD,a.phase);assertTrue(a.manual)
    }
}
