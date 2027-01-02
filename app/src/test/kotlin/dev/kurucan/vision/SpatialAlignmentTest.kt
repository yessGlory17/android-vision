package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class SpatialAlignmentTest {
    private fun f(slot:Int,yaw:Float,pitch:Float=0f,d:Float=2f,w:Float=12f,h:Float=10f)=
        SpatialAlignment.Footprint(slot,yaw,pitch,d,w,h)
    @Test fun nearbyEdgesSnapWithGapAndTopAlignment() {
        val neighbor=f(1,0f,h=11f)
        val moving=f(2,25f,pitch=2f,h=9f)
        val snap=SpatialAlignment.suggest(moving,listOf(neighbor))!!
        assertEquals(25.8f,snap.yaw,.001f)
        assertEquals(2f,snap.pitch,.001f)
        assertEquals(1,snap.neighbor)
    }
    @Test fun farAwayDifferentDepthAndOccupiedTargetDoNotSnap() {
        val a=f(1,0f)
        assertNull(SpatialAlignment.suggest(f(2,45f),listOf(a)))
        assertNull(SpatialAlignment.suggest(f(2,25f,d=3f),listOf(a)))
        assertNull(SpatialAlignment.suggest(f(2,25f),listOf(a,f(3,49f))))
    }
    @Test fun wraparoundAndBothSides() {
        val snap=SpatialAlignment.suggest(f(2,-154f),listOf(f(1,180f)))!!
        assertEquals(25.8f,SpatialGesture.angle(snap.yaw-180f),.001f)
        assertEquals(-25.8f,SpatialAlignment.suggest(f(2,-25f),listOf(f(1,0f)))!!.yaw,.001f)
    }
    @Test fun newWindowUsesFreeSpaceAndKeepsExistingImmutable() {
        val a=f(1,0f); val b=f(2,49f)
        val loc=SpatialAlignment.findSpace(0f,f(3,0f),listOf(a,b),false)
        assertTrue(kotlin.math.abs(loc.yaw)>=25.8f || kotlin.math.abs(loc.pitch)>=21.8f)
        assertEquals(0f,a.yaw,0f);assertEquals(49f,b.yaw,0f)
        assertEquals(0f,SpatialAlignment.findSpace(0f,f(3,0f),emptyList(),false).yaw,0f)
    }
}
