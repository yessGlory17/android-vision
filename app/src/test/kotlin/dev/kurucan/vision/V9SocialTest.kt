package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class V9SocialTest{
    @Test fun sustainedAttentionAndCooldown(){
        val s=V9Social()
        repeat(17){assertNull(s.tick(100f,3f,1f,true))}
        assertEquals(V9Social.Event.ATTENTION,s.tick(100f,3f,1f,true))
        repeat(300){assertNull(s.tick(100f,3f,1f,true))}
        s.tick(100f,3f,.8f,true)
        repeat(17){assertNull(s.tick(100f,3f,1f,true))}
        assertEquals(V9Social.Event.ATTENTION,s.tick(100f,3f,1f,true))
    }
    @Test fun proximityRespectsEligibility(){
        val s=V9Social()
        assertNull(s.tick(100f,1.5f,1f,false))
        assertEquals(V9Social.Event.NEAR,s.tick(100f,1.5f,1f,true))
        repeat(300){assertNull(s.tick(100f,1.5f,1f,true))}
    }
}
