package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class V9DanceLoopTest{
    @Test fun sequenceRepeatsFullClipsWithoutMusic(){
        val clips=listOf(V9Clip("idle","Idle","Base","loop","full",4f),V9Clip("dance1","One","Danças HD","once","full",4f,listOf(100,200)),V9Clip("dance2","Two","Danças HD","once","full",4f,listOf(100,200))).associateBy{it.id}
        val b=V9Behavior(clips)
        assertTrue(b.startDanceLoop(emptyList()))
        b.tick(100f,true,true,false,emptyList());assertEquals("dance1",b.key)
        repeat(3){b.tick(100f,true,true,false,emptyList())}
        b.tick(100f,true,true,false,emptyList());assertEquals("dance2",b.key)
        repeat(3){b.tick(100f,true,true,false,emptyList())}
        b.tick(100f,true,true,false,emptyList());assertEquals("dance1",b.key)
        b.stopDanceLoop();assertFalse(b.danceLoop);assertEquals("idle",b.key)
    }
}
