package dev.kurucan.vision

import kotlin.math.exp

/** Frame-rate independent opacity, without displacement or scale effects. */
object MotionPolicy {
    const val ENTER_RATE=24f
    const val EXIT_RATE=28f
    const val CHROME_RATE=26f
    const val CONTENT_RATE=20f
    fun ease(dt:Float,rate:Float):Float =
        if(dt.isFinite() && rate.isFinite()) (1f-exp(-dt.coerceAtLeast(0f)*rate.coerceAtLeast(0f))).coerceIn(0f,1f) else 0f
    fun opacity(current:Float,visible:Boolean,ease:Float):Float {
        val target=if(visible) 1f else 0f
        val next=current+(target-current)*ease.coerceIn(0f,1f)
        return if(next<.005f) 0f else if(next>.995f) 1f else next
    }
    fun windowEase(dt:Float,visible:Boolean)=ease(dt,if(visible) ENTER_RATE else EXIT_RATE)
    fun holdPose(mouse:Boolean,pressed:Boolean,grabbing:Boolean,resizing:Boolean)=
        mouse && pressed && !grabbing && !resizing
}
