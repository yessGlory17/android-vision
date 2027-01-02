package dev.kurucan.vision

import kotlin.math.*

/** Conservative center-direction guide, not a lens-specific visibility test. */
object SpatialNavigation {
    enum class Direction(val label:String) { CENTER(""), LEFT("← Esquerda"), RIGHT("Direita →"), UP("↑ Acima"), DOWN("↓ Abaixo"), BEHIND("↶ Atrás") }
    data class Bearing(val yaw:Float,val pitch:Float,val distance:Float)
    fun bearing(pos:GroupMotion.Vec,eye:GroupMotion.Vec):Bearing {
        val v=pos-eye
        val d=hypot(hypot(v.x,v.y),v.z).coerceAtLeast(.01f)
        return Bearing(Math.toDegrees(atan2(-v.x,-v.z).toDouble()).toFloat(),
            Math.toDegrees(asin((v.y/d).coerceIn(-1f,1f)).toDouble()).toFloat(),d)
    }
    fun direction(yaw:Float,pitch:Float,headYaw:Float,headPitch:Float):Direction {
        val x=SpatialGesture.angle(yaw-headYaw)
        val y=pitch-headPitch
        if(abs(x)>=105f) return Direction.BEHIND
        if(abs(x)<=25f && abs(y)<=18f) return Direction.CENTER
        return if(abs(x)/25f>=abs(y)/18f) {
            if(x>0) Direction.LEFT else Direction.RIGHT
        } else if(y>0) Direction.UP else Direction.DOWN
    }
    /** Rigid movement places the selected center at the desired bearing without rescaling. */
    fun recall(selected:GroupMotion.Pose,members:List<GroupMotion.Pose>,eye:GroupMotion.Vec,
               yaw:Float,pitch:Float):List<GroupMotion.Pose> {
        val b=bearing(selected.pos,eye)
        val delta=SpatialGesture.angle(yaw-b.yaw)
        val horizontal=hypot(selected.pos.x-eye.x,selected.pos.z-eye.z)
        val targetY=eye.y+horizontal*tan(Math.toRadians(pitch.coerceIn(-30f,30f).toDouble())).toFloat()
        val vertical=targetY-selected.pos.y
        return members.map { GroupMotion.rotate(it,eye,delta,vertical) }
    }
}
