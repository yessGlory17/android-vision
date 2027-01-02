package dev.kurucan.vision

import kotlin.math.*

/** Rigid translation along the arc axis, not independent radial scaling. */
object GroupDepth {
    const val NEAR=1.15f
    const val FAR=6f
    const val STEP=.30f
    data class Result(val poses:List<GroupMotion.Pose>,val applied:Float,val depth:Float)
    fun axis(yaw:Float,pitch:Float):GroupMotion.Vec {
        val a=Math.toRadians(yaw.toDouble())
        val b=Math.toRadians(pitch.toDouble())
        return GroupMotion.Vec((-sin(a)*cos(b)).toFloat(),sin(b).toFloat(),(-cos(a)*cos(b)).toFloat())
    }
    private fun dot(a:GroupMotion.Vec,b:GroupMotion.Vec)=a.x*b.x+a.y*b.y+a.z*b.z
    fun move(poses:List<GroupMotion.Pose>,eye:GroupMotion.Vec,yaw:Float,pitch:Float,requested:Float):Result {
        if(poses.isEmpty()) return Result(emptyList(),0f,0f)
        val dir=axis(yaw,pitch)
        val depths=poses.map { dot(it.pos-eye,dir) }
        val low=minOf(0f,NEAR-depths.minOrNull()!!)
        val high=maxOf(0f,FAR-depths.maxOrNull()!!)
        val delta=if(requested.isFinite()) requested.coerceIn(low,high) else 0f
        val shift=GroupMotion.Vec(dir.x*delta,dir.y*delta,dir.z*delta)
        return Result(poses.map { it.copy(pos=it.pos+shift) },delta,depths.average().toFloat()+delta)
    }
}
