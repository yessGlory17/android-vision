package dev.kurucan.vision

import kotlin.math.*

/** Pure gesture geometry: continuous dead zones and bounded reach. */
object SpatialGesture {
    fun angle(degrees: Float): Float = ((degrees + 540f) % 360f + 360f) % 360f - 180f
    fun deadZone(delta: Float, radius: Float): Float = sign(delta) * (abs(delta) - radius).coerceAtLeast(0f)
    fun reachFactor(ratio: Float): Float {
        if (!ratio.isFinite() || ratio <= 0f) return 1f
        return (1f + deadZone(ratio - 1f, 0.08f) * 1.5f).coerceIn(0.65f, 1.65f)
    }
    fun resizeFrom(initial: Float, delta: Float): Float = initial + 2f * deadZone(delta, 0.018f)
    fun intentionalMove(yaw: Float, pitch: Float, reach: Float, hand: Boolean): Boolean =
        hypot(yaw, pitch) > (if (hand) 2.5f else 1.2f) || abs(reach - 1f) > 0.10f
}
