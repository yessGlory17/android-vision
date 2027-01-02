package dev.kurucan.vision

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
        fun onPinchCancel() = onPinchUp()
        fun onHandLost()
    }

    private var seen = false
    private var down = false
    private var closedFrames = 0
    private var openFrames = 0
    private var missing = 0

    /** [gap]: thumb-to-index fingertip distance / palm size, measured in 3D. */
    fun update(tips: FloatArray, gap: Float, depth: Float, palm: Float = 0f) {
        missing = 0
        seen = true
        sink.onHand(tips, ((FAR - gap) / (FAR - CLOSE)).coerceIn(0f, 1f), depth, palm)
        if (!down) {
            closedFrames = if (gap < CLOSE) closedFrames + 1 else 0
            if (closedFrames >= 2) {
                down = true
                openFrames = 0
                sink.onPinchDown()
            }
        } else {
            openFrames = if (gap > OPEN) openFrames + 1 else 0
            if (openFrames >= 2) release()
        }
    }

    /** The hand left the image; a few frames of tolerance are allowed. */
    fun lost() {
        // The hand often vanishes for a few frames while pinched; don't release mid-drag.
        if (seen && ++missing >= if (down) 12 else 6) reset()
    }

    fun reset() {
        closedFrames = 0
        openFrames = 0
        if (down) { down = false; sink.onPinchCancel() }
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
        const val CLOSE = 0.34f
        const val OPEN = 0.48f
        const val FAR = 1.0f
    }
}
