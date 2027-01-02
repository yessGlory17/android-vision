package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class GroupErgonomicsTest {
    private val eye=GroupMotion.Vec(0f,0f,0f)
    private val poses=listOf(-1f,0f,1f).map { GroupMotion.Pose(GroupMotion.Vec(it,0f,-2.5f),0f,0f,1f) }
    @Test fun curveRetainsCentroidAndScale() {
        for(bend in GroupErgonomics.bends) {
            val moved=GroupErgonomics.curve(poses,listOf(1f,1.3f,1f),0f,bend)
            assertEquals(bend.toFloat(),moved[1].yaw-moved[0].yaw,.001f)
            assertEquals(bend.toFloat(),moved[2].yaw-moved[1].yaw,.001f)
            assertEquals(0f,GroupErgonomics.center(moved).distance(GroupErgonomics.center(poses)),.0001f)
            assertEquals(poses.map { it.scale },moved.map { it.scale })
        }
    }
    @Test fun flatEdgesKeepGap() {
        val p=GroupErgonomics.curve(poses,listOf(1f,1.3f,1f),0f,0)
        assertEquals(1.2f,p[0].pos.distance(p[1].pos),.0001f)
    }
    @Test fun liftAndTiltIndependentAndBounded() {
        val lifted=GroupErgonomics.lift(poses,eye,.15f)
        assertEquals(.15f,lifted[0].pos.y,.0001f)
        assertEquals(poses[0].pos.distance(poses[1].pos),lifted[0].pos.distance(lifted[1].pos),.0001f)
        val tilted=GroupErgonomics.tilt(lifted,100f)
        assertEquals(45f,tilted[0].pitch,0f)
        assertEquals(lifted.map { it.pos },tilted.map { it.pos })
        assertEquals(30f,SpatialNavigation.bearing(GroupErgonomics.center(GroupErgonomics.lift(poses,eye,100f)),eye).pitch,.001f)
    }
}
