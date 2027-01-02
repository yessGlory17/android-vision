package dev.kurucan.vision

import kotlin.math.*

/** Conservative angular footprints around the current viewer, including window chrome. */
object SpatialAlignment {
    const val GAP = 1.8f
    data class Footprint(val slot:Int,val yaw:Float,val pitch:Float,val distance:Float,
                         val halfW:Float,val halfH:Float)
    data class Snap(val neighbor:Int,val yaw:Float,val pitch:Float)
    data class Location(val yaw:Float,val pitch:Float)
    fun halfAngle(length:Float,scale:Float,distance:Float):Float =
        Math.toDegrees(atan((length*scale/(2f*distance.coerceAtLeast(.5f))).toDouble())).toFloat()
    private fun separation(a:Float,b:Float)=abs(SpatialGesture.angle(a-b))
    private fun overlap(a:Footprint,b:Footprint):Float {
        val x=(a.halfW+b.halfW+GAP-separation(a.yaw,b.yaw)).coerceAtLeast(0f)
        val y=(a.halfH+b.halfH+GAP-abs(a.pitch-b.pitch)).coerceAtLeast(0f)
        return x*y
    }
    /** Only propose a nearby horizontal edge. Never move the neighbor. */
    fun suggest(moving:Footprint,others:List<Footprint>):Snap? {
        var best:Snap?=null
        var bestScore=Float.POSITIVE_INFINITY
        for(n in others) {
            if(n.slot==moving.slot || abs(n.distance-moving.distance)>.55f) continue
            if(abs(n.pitch-moving.pitch)>minOf(10f,(n.halfH+moving.halfH)*.65f)) continue
            val delta=SpatialGesture.angle(moving.yaw-n.yaw)
            if(abs(delta)<1f) continue
            val edge=n.halfW+moving.halfW+GAP
            val error=abs(abs(delta)-edge)
            if(error>3.2f) continue
            val topAligned=n.pitch+n.halfH-moving.halfH
            val pitch=if(abs(topAligned-moving.pitch)<=3f) topAligned
                else if(abs(n.pitch-moving.pitch)<=2f) n.pitch else moving.pitch
            if(pitch !in -60f..60f) continue
            val yaw=n.yaw+sign(delta)*edge
            val result=moving.copy(yaw=yaw,pitch=pitch)
            if(others.any { it.slot!=moving.slot && it.slot!=n.slot && overlap(result,it)>.05f }) continue
            val score=error+abs(pitch-moving.pitch)*.35f
            if(score<bestScore) { bestScore=score; best=Snap(n.slot,yaw,pitch) }
        }
        return best
    }

    /** Search available angular space; retain all existing window positions. */
    fun findSpace(center:Float,moving:Footprint,others:List<Footprint>,compact:Boolean):Location {
        val step=if(compact) 34f else 49f
        val candidates=mutableListOf(Location(center,0f))
        for(pitch in listOf(0f,30f,-30f,55f,-55f)) {
            for(offset in listOf(0f,step,-step,step*2,-step*2,130f,-130f,179f)) {
                candidates.add(Location(center+offset,pitch))
            }
        }
        // Also search immediately beside each existing screen at the current depth.
        for(n in others) for(side in listOf(-1f,1f)) {
            candidates.add(Location(n.yaw+side*(n.halfW+moving.halfW+GAP+.1f),n.pitch.coerceIn(-55f,55f)))
        }
        return candidates.minByOrNull { c ->
            val proposed=moving.copy(yaw=c.yaw,pitch=c.pitch)
            val collisions=others.sumOf { overlap(proposed,it).toDouble() }
            collisions*1000.0+separation(c.yaw,center)+abs(c.pitch)*1.8
        } ?: Location(center,0f)
    }
}
