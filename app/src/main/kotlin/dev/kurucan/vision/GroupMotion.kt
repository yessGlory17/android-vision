package dev.kurucan.vision

import kotlin.math.*

/** Common rigid yaw rotation and vertical translation; mutual distances stay fixed. */
object GroupMotion {
    data class Vec(val x:Float,val y:Float,val z:Float) {
        operator fun plus(b:Vec)=Vec(x+b.x,y+b.y,z+b.z)
        operator fun minus(b:Vec)=Vec(x-b.x,y-b.y,z-b.z)
        fun distance(b:Vec):Float=hypot(hypot(x-b.x,y-b.y),z-b.z)
    }
    data class Pose(val pos:Vec,val yaw:Float,val pitch:Float,val scale:Float)
    fun rotate(p:Pose,pivot:Vec,yawDelta:Float,vertical:Float):Pose {
        val a=Math.toRadians(yawDelta.toDouble())
        val c=cos(a).toFloat(); val s=sin(a).toFloat()
        val v=p.pos-pivot
        return p.copy(pos=pivot+Vec(c*v.x+s*v.z,v.y+vertical,-s*v.x+c*v.z),
            yaw=SpatialGesture.angle(p.yaw+yawDelta))
    }
    fun vertical(radius:Float,initialPitch:Float,newPitch:Float):Float {
        val a=tan(Math.toRadians(initialPitch.coerceIn(-30f,30f).toDouble()))
        val b=tan(Math.toRadians(newPitch.coerceIn(-30f,30f).toDouble()))
        return (radius.coerceIn(.5f,5f)*(b-a)).toFloat()
    }
}
