package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9AmbientSoundTest{
 @Test fun modes(){assertEquals(0,V9AmbientSound.mode(false,0,2,0,false));assertEquals(2,V9AmbientSound.mode(true,0,2,0,false));assertEquals(1,V9AmbientSound.mode(true,4,0,0,false));assertEquals(0,V9AmbientSound.mode(true,0,2,2,false));assertEquals(0,V9AmbientSound.mode(true,0,2,0,true))}
 @Test fun loopEdges(){val pcm=V9AmbientSound.samples(2,1000);assertEquals(16000,pcm.size);assertEquals(0,pcm.first().toInt());assertEquals(0,pcm.last().toInt());assertTrue(pcm.any{it.toInt()!=0})}
}
