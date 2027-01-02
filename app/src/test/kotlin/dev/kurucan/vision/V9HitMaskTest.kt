package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class V9HitMaskTest{
    @Test fun transparentPixelsPassThroughAndMirroringMatchesSprite(){
        val m=V9HitMask(2,2,booleanArrayOf(true,false,false,false))
        assertTrue(m.contains(.1f,.1f))
        assertFalse(m.contains(.8f,.1f))
        assertTrue(m.contains(.8f,.1f,true))
        assertFalse(m.contains(.1f,.8f))
        assertFalse(m.contains(-.1f,.1f))
        assertFalse(m.contains(Float.NaN,.1f))
    }
}
