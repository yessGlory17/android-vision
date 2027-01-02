package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class GroupMotionTest {
    private val origin=GroupMotion.Vec(0f,0f,0f)
    private val a=GroupMotion.Pose(GroupMotion.Vec(-1f,0f,-2f),25f,0f,1.1f)
    private val b=GroupMotion.Pose(GroupMotion.Vec(0f,0f,-2.2f),0f,0f,.9f)
    private val c=GroupMotion.Pose(GroupMotion.Vec(1f,.1f,-2f),-25f,2f,1f)
    @Test fun allDistancesAndScalesArePreserved() {
        val source=listOf(a,b,c)
        val moved=source.map { GroupMotion.rotate(it,origin,37f,.65f) }
        for(i in source.indices) {
            assertEquals(source[i].scale,moved[i].scale,0f)
            assertEquals(source[i].pitch,moved[i].pitch,0f)
            for(j in source.indices) assertEquals(source[i].pos.distance(source[j].pos),
                moved[i].pos.distance(moved[j].pos),.0001f)
        }
        assertEquals(62f,moved[0].yaw,.0001f)
    }
    @Test fun repeatedUpdatesUseInitialPoseWithoutDrift() {
        val first=GroupMotion.rotate(b,origin,40f,.2f)
        assertEquals(first,GroupMotion.rotate(b,origin,40f,.2f))
        assertEquals(b,GroupMotion.rotate(b,origin,0f,0f))
    }
    @Test fun verticalMotionIsBounded() {
        assertEquals(GroupMotion.vertical(2.2f,0f,30f),GroupMotion.vertical(2.2f,0f,80f),0f)
        assertEquals(0f,GroupMotion.vertical(2.2f,10f,10f),0f)
        assertTrue(GroupMotion.vertical(2.2f,0f,-15f)<0f)
    }
}
