package dev.kurucan.vision

/** Resize in the original panel plane, with the opposite corner fixed. */
object CornerResize {
    data class Size(val w: Float, val h: Float)
    fun free(w: Float, h: Float, dx: Float, dy: Float, hand: Boolean): Size {
        val zone = if (hand) .018f else 0f
        return Size(w + SpatialGesture.deadZone(dx,zone), h + SpatialGesture.deadZone(dy,zone))
    }
    fun proportional(w: Float, h: Float, dx: Float, dy: Float, min: Float, max: Float): Size {
        val factor = (1f + (dx*w + dy*h)/(w*w+h*h)).coerceIn(min,max)
        return Size(w*factor,h*factor)
    }
    fun centerOffset(oldW:Float, oldH:Float, newW:Float, newH:Float) =
        Size((newW-oldW)*.5f,(oldH-newH)*.5f)
}
