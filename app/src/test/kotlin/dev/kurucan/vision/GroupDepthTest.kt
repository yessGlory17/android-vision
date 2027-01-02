package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class GroupDepthTest {
    private val eye=GroupMotion.Vec(0f,0f,0f)
    private val poses=listOf(
        GroupMotion.Pose(GroupMotion.Vec(-1f,.2f,-2f),25f,0f,1f),
        GroupMotion.Pose(GroupMotion.Vec(0f,.2f,-2.2f),0f,0f,.9f),
        GroupMotion.Pose(GroupMotion.Vec(1f,.2f,-2f),-25f,0f,1f))
    @Test fun rigidTranslationKeepsAllDistancesAndOrientations() {
        val r=GroupDepth.move(poses,eye,0f,0f,-.3f)
        assertEquals(-.3f,r.applied,0f)
        assertEquals(-1.7f,r.poses[0].pos.z,.0001f)
        for(i in poses.indices) {
            assertEquals(poses[i].scale,r.poses[i].scale,0f)
            assertEquals(poses[i].yaw,r.poses[i].yaw,0f)
            for(j in poses.indices) assertEquals(poses[i].pos.distance(poses[j].pos),r.poses[i].pos.distance(r.poses[j].pos),.0001f)
        }
    }
    @Test fun limitsClampWholeGroupNotIndividualMembers() {
        val near=GroupDepth.move(poses,eye,0f,0f,-99f)
        assertEquals(-GroupDepth.NEAR,near.poses[0].pos.z,.0001f)
        assertEquals(0f,GroupDepth.move(near.poses,eye,0f,0f,-.3f).applied,.0001f)
        val far=GroupDepth.move(poses,eye,0f,0f,99f)
        assertEquals(-GroupDepth.FAR,far.poses[1].pos.z,.0001f)
    }
    @Test fun rotatedAxisAndInvalidInput() {
        val p=GroupMotion.Pose(GroupMotion.Vec(-2f,0f,0f),90f,0f,1f)
        assertEquals(-2.3f,GroupDepth.move(listOf(p),eye,90f,0f,.3f).poses.single().pos.x,.0001f)
        assertEquals(0f,GroupDepth.move(poses,eye,0f,0f,Float.NaN).applied,0f)
        assertTrue(GroupDepth.move(emptyList(),eye,0f,0f,1f).poses.isEmpty())
    }
}
