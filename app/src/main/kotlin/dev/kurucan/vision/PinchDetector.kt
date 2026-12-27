package dev.kurucan.vision

import android.os.SystemClock

/** Turns per-frame hand position and finger gap into pointer movement and clicks. */
class PinchDetector(private val sink: Sink) {
    interface Sink {
        /**
         * A hand is visible. [tips]: x,y view-angle tangents of the five fingertips (thumb to pinky),
         * [closeness]: 0 open, 1 pinched, [depth]: hand distance from the camera (meters, approximate),
         * [palm]: 1 palm facing the user, -1 back of the hand, 0 unknown.
         */
        fun onHand(tips: FloatArray, closeness: Float, depth: Float, palm: Float)
        fun onPinchDown()
        fun onPinchUp()
        fun onHandLost()
    }

    private var seen = false
    private var down = false
    private var closedFrames = 0
    private var openFrames = 0
    private var missing = 0
    private var smoothGap = -1f
    private var lastUpdate = 0L

    /** Worker-thread only; exposed for the tuning log. */
    val smoothedGap: Float get() = smoothGap

    /** [rawGap]: thumb-to-index fingertip distance / palm size, measured in 3D. */
    fun update(tips: FloatArray, rawGap: Float, depth: Float, palm: Float = 0f) {
        missing = 0
        seen = true
        // How far apart detections arrive: sparse frames shouldn't pay multi-frame confirmation latency.
        val now = SystemClock.uptimeMillis()
        val needed = if (now - lastUpdate < 100) 2 else 1
        lastUpdate = now
        // Smoothing kills fingertip jitter, which used to flip the pinch state on every noisy frame.
        // Near-symmetric rates: a slow opening average made releases lag the actual finger.
        val prev = if (smoothGap < 0f) rawGap else smoothGap
        smoothGap = prev + (rawGap - prev) * (if (rawGap < prev) 0.55f else 0.5f)
        val gap = smoothGap
        sink.onHand(tips, ((FAR - gap) / (FAR - CLOSE)).coerceIn(0f, 1f), depth, palm)
        // Waiting two frames costs ~70ms at good frame rates but doubles the delay when detections are sparse.
        if (!down) {
            closedFrames = if (gap < CLOSE) closedFrames + 1 else 0
            // A fully closed pinch is unambiguous; one smoothed frame of it is enough to click.
            if (closedFrames >= needed || gap < STRONG) {
                down = true
                openFrames = 0
                sink.onPinchDown()
            }
        } else {
            openFrames = if (gap > OPEN) openFrames + 1 else 0
            // Wide open is unambiguous: drop the press at once instead of waiting out the frame count.
            if (openFrames >= 2 || gap > STRONG_OPEN) release()
        }
    }

    /** The hand left the image; a few frames of tolerance are allowed. */
    fun lost() {
        // The hand often vanishes for a few frames while pinched; don't release mid-drag.
        if (seen && ++missing >= if (down) 12 else 6) reset()
    }

    fun reset() {
        release()
        smoothGap = -1f
        if (seen) sink.onHandLost()
        seen = false
    }

    private fun release() {
        closedFrames = 0
        if (down) {
            down = false
            sink.onPinchUp()
        }
    }

    private companion object {
        const val CLOSE = 0.38f
        const val STRONG = 0.24f
        const val OPEN = 0.5f
        const val STRONG_OPEN = 0.6f
        const val FAR = 1.0f
    }
}
