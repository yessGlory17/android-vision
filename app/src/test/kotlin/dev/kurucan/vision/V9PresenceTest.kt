package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9PresenceTest {
    private fun actor()=V9Behavior(listOf("idle","talk","think").associateWith{V9Clip(it,it,"test","once","full",8f)})
    @Test fun sustainedSpeech(){val a=actor();a.conversation(V9Conversation.State.SPEAKING,emptyList());repeat(120){a.tick(100f,true,true,false,emptyList())};assertEquals("talk",a.key);assertEquals(V9Behavior.Phase.ACTION,a.phase);assertTrue(a.frame in 0..7);a.conversation(V9Conversation.State.IDLE,emptyList());assertEquals("idle",a.key)}
    @Test fun manualPoseProtected(){val a=actor();a.play("think",false,emptyList());a.conversation(V9Conversation.State.SPEAKING,emptyList());assertEquals("think",a.key);assertTrue(a.manual)}
}
