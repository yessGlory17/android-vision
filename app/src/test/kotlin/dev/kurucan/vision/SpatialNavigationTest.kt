package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class SpatialNavigationTest {
    @Test fun directionsAndWraparound() {
        assertEquals(SpatialNavigation.Direction.CENTER,SpatialNavigation.direction(5f,0f,0f,0f))
        assertEquals(SpatialNavigation.Direction.LEFT,SpatialNavigation.direction(40f,0f,0f,0f))
        assertEquals(SpatialNavigation.Direction.RIGHT,SpatialNavigation.direction(-40f,0f,0f,0f))
        assertEquals(SpatialNavigation.Direction.UP,SpatialNavigation.direction(0f,30f,0f,0f))
        assertEquals(SpatialNavigation.Direction.DOWN,SpatialNavigation.direction(0f,-30f,0f,0f))
        assertEquals(SpatialNavigation.Direction.BEHIND,SpatialNavigation.direction(180f,0f,0f,0f))
        assertEquals(SpatialNavigation.Direction.CENTER,SpatialNavigation.direction(-179f,0f,179f,0f))
    }
    @Test fun recallPreservesGroupDistancesAndScales() {
        val eye=GroupMotion.Vec(0f,0f,0f)
        val a=GroupMotion.Pose(GroupMotion.Vec(-2f,.4f,0f),90f,0f,1.2f)
        val b=GroupMotion.Pose(GroupMotion.Vec(-2f,.3f,-1f),65f,0f,.9f)
        val moved=SpatialNavigation.recall(a,listOf(a,b),eye,0f,10f)
        val bearing=SpatialNavigation.bearing(moved[0].pos,eye)
        assertEquals(0f,bearing.yaw,.0001f)
        assertEquals(10f,bearing.pitch,.0001f)
        assertEquals(a.pos.distance(b.pos),moved[0].pos.distance(moved[1].pos),.0001f)
        assertEquals(a.scale,moved[0].scale,0f)
        assertEquals(b.scale,moved[1].scale,0f)
    }
}
