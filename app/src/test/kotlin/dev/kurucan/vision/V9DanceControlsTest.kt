package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9DanceControlsTest {
    private fun actor()=V9Behavior(listOf(V9Clip("idle","Idle","Base","loop","full",8f),V9Clip("talk","Talk","Base","loop","full",8f),V9Clip("a","A","Danças HD","loop","full",8f),V9Clip("b","B","Danças HD","loop","full",8f)).associateBy{it.id})
    @Test fun skipAdvances(){val a=actor();a.startDanceLoop(emptyList());a.tick(100f,true,true,true,emptyList());assertEquals("a",a.key);assertTrue(a.skipDance());a.tick(100f,true,true,true,emptyList());assertEquals("b",a.key);assertEquals(2,a.danceSequencePosition)}
    @Test fun pausedSequenceCanStop(){val a=actor();a.startDanceLoop(emptyList());a.conversation(V9Conversation.State.SPEAKING,emptyList());assertTrue(a.danceSequenceActive);assertTrue(a.danceSequencePaused);a.stopDanceLoop();assertFalse(a.danceSequenceActive)}
}
