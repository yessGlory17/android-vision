package dev.kurucan.vision

/** Preview clocks are independent of world animation and retain authored frame durations. */
object V9Preview {
    fun frame(clip:V9Clip,time:Float):Int{
        val t=if(time.isFinite())time.coerceAtLeast(0f) else 0f
        if(clip.timing.isNotEmpty()){
            val total=clip.timing.sum()
            return if(total>0)V9Behavior.timedFrame(t%total,clip.timing) else 0
        }
        if(clip.mode=="poses")return 2
        return V9Behavior.frameFor(t,clip.fps,if(clip.mode=="pingpong")"pingpong" else "loop")
    }
}
