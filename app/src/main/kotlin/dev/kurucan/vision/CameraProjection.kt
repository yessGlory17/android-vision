package dev.kurucan.vision

/** Rectilinear approximation from the lens and sensor dimensions, before rotating the image. */
data class CameraProjection(val sensorWidth: Float, val sensorHeight: Float, val focalLength: Float) {
    val coverage get() = kotlin.math.hypot(sensorWidth, sensorHeight) / focalLength

    /** fx, fy, cx, cy normalized to the full, upright analysis image. Streams center-crop the sensor. */
    fun forImage(width: Int, height: Int, rotation: Int): FloatArray {
        val sensorAspect = sensorWidth / sensorHeight
        val aspect = width.toFloat() / height
        var fx = focalLength / sensorWidth
        var fy = focalLength / sensorHeight
        if (aspect > sensorAspect) fy *= aspect / sensorAspect else fx *= sensorAspect / aspect
        if (rotation % 180 != 0) return floatArrayOf(fy, fx, 0.5f, 0.5f)
        return floatArrayOf(fx, fy, 0.5f, 0.5f)
    }

    companion object {
        // Only used when a device omits lens metadata; never used to rank lenses.
        val FALLBACK = CameraProjection(1.388f, 1.042f, 1f)
    }
}
