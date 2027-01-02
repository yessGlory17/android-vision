package dev.kurucan.vision

import kotlin.math.*

/** Layout presets for flat panels; no virtual display or content resizing. */
object GroupErgonomics {
    val bends=listOf(0,15,30,45)
    const val HEIGHT_STEP=.15f
    const val TILT_STEP=5f
    fun validBend(bend:Int)=bend==-1 || bend in bends
    fun center(poses:List<GroupMotion.Pose>):GroupMotion.Vec =
        if(poses.isEmpty()) GroupMotion.Vec(0f,0f,0f) else GroupMotion.Vec(
            poses.map { it.pos.x }.average().toFloat(),
            poses.map { it.pos.y }.average().toFloat(),
            poses.map { it.pos.z }.average().toFloat())
    private fun right(yaw:Float):GroupMotion.Vec {
        val a=Math.toRadians(yaw.toDouble())
        return GroupMotion.Vec(cos(a).toFloat(),0f,-sin(a).toFloat())
    }
    private fun times(v:GroupMotion.Vec,f:Float)=GroupMotion.Vec(v.x*f,v.y*f,v.z*f)
    /** Slot order follows original arc (right to left). Adjacent horizontal edges share a small gap. */
    fun curve(poses:List<GroupMotion.Pose>,widths:List<Float>,yaw:Float,bend:Int,
              anchor:GroupMotion.Vec=center(poses)):List<GroupMotion.Pose> {
        require(poses.size==widths.size && bend in bends)
        if(poses.isEmpty()) return emptyList()
        val angles=poses.indices.map { yaw+(it-(poses.size-1)/2f)*bend }
        val positions=mutableListOf(GroupMotion.Vec(0f,0f,0f))
        for(i in 1 until poses.size) {
            val a=widths[i-1]*poses[i-1].scale/2f+.025f
            val b=widths[i]*poses[i].scale/2f+.025f
            positions.add(positions.last()-times(right(angles[i-1]),a)-times(right(angles[i]),b))
        }
        val mean=center(poses.mapIndexed { i,p -> p.copy(pos=positions[i]) })
        return poses.mapIndexed { i,p -> p.copy(pos=anchor+positions[i]-mean,yaw=SpatialGesture.angle(angles[i])) }
    }
    fun lift(poses:List<GroupMotion.Pose>,eye:GroupMotion.Vec,delta:Float):List<GroupMotion.Pose> {
        if(poses.isEmpty() || !delta.isFinite()) return poses
        val p=center(poses)-eye
        val limit=hypot(p.x,p.z)*tan(Math.toRadians(30.0)).toFloat()
        val actual=delta.coerceIn(minOf(0f,-limit-p.y),maxOf(0f,limit-p.y))
        return poses.map { it.copy(pos=it.pos+GroupMotion.Vec(0f,actual,0f)) }
    }
    fun tilt(poses:List<GroupMotion.Pose>,delta:Float):List<GroupMotion.Pose> {
        if(poses.isEmpty() || !delta.isFinite()) return poses
        val actual=delta.coerceIn(minOf(0f,-45f-poses.minOf { it.pitch }),maxOf(0f,45f-poses.maxOf { it.pitch }))
        return poses.map { it.copy(pitch=it.pitch+actual) }
    }
}
