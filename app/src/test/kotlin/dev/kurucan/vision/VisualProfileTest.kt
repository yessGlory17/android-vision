package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class VisualProfileTest {
    @Test fun filterFollowsRenderScale() {
        assertEquals(1f,VisualProfile.centerWeight(VisualProfile.AUTO,.70f),0f)
        assertEquals(1f,VisualProfile.centerWeight(VisualProfile.AUTO,1f),0f)
        assertEquals(0f,VisualProfile.centerWeight(VisualProfile.AUTO,1.15f),0f)
        assertEquals(.75f,VisualProfile.centerWeight(VisualProfile.READ,1.15f),0f)
        assertEquals(1f,VisualProfile.centerWeight(VisualProfile.READ,.85f),0f)
        assertEquals(0f,VisualProfile.centerWeight(VisualProfile.SOFT,.70f),0f)
    }
    @Test fun stereoSampleBoundsDoNotOverlap() {
        val left=VisualProfile.eyeBounds(0,2340)
        val right=VisualProfile.eyeBounds(1,2340)
        assertTrue(left.first>0f && left.second<.5f)
        assertTrue(right.first>.5f && right.second<1f)
        assertEquals(1f/2340,right.first-left.second,.00001f)
    }
    @Test fun comfortControlsHaveLimits() {
        assertEquals(.65f,VisualProfile.brightness(10),.0001f)
        assertEquals(1f,VisualProfile.brightness(200),.0001f)
        assertEquals(0f,VisualProfile.warmth(-10),0f)
        assertEquals(.2f,VisualProfile.warmth(90),.0001f)
    }
}
