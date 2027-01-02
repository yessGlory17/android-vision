package dev.kurucan.vision

import android.opengl.Matrix

class Element(var x: Float, var y: Float, var w: Float, var h: Float, val mode: Int) {
    var z = 0f
    var radius = 0f
    var tex = 0
    /** Front layer of the icon. */
    var front = 0
    var color = floatArrayOf(1f, 1f, 1f, 1f)
    var alpha = 1f
    /** How far it moves toward the viewer when gazed at (meters). */
    var lift = 0f
    var hitPad = 0f
    var blocks = mode == Shaders.GLASS
    var window: AppWindow? = null
    var grab = false
    /** Window corner resize handle. */
    var corner = false
    /** Secondary controls are available on the focused monitor only. */
    var secondaryChrome = false
    var chromeIndicator = false
    var page = -1
    var onClick: (() -> Unit)? = null
    var onLong: (() -> Unit)? = null
    var hover = 0f
    var press = 0f

    val interactive get() = onClick != null || window != null || grab || corner
}

/**
 * A flat surface in space. Positive yaw is left, positive pitch is up (degrees).
 * UI panels follow the head ([anchor] + direction * [dist]); windows ([free]) stay at a fixed point in the room.
 */
class Panel(var yaw: Float = 0f, var pitch: Float = 0f, var dist: Float, val free: Boolean = false) {
    val elements = ArrayList<Element>()
    val matrix = FloatArray(16)
    var alpha = 0f
    var visible = false
    /** Targets for smooth transitions. */
    var targetYaw = yaw
    var targetPitch = pitch
    val pos = FloatArray(3)
    val targetPos = FloatArray(3)
    var scale = 1f
    var targetScale = 1f

    fun add(e: Element): Element = e.also(elements::add)

    /** Keep the gaze highlight from flickering when content is rebuilt. */
    fun rebuild(build: () -> Unit) {
        val old = ArrayList(elements)
        elements.clear()
        build()
        if (old.size == elements.size) for (i in old.indices) elements[i].hover = old[i].hover
    }

    /** Snap to the target without animating. */
    fun settle() {
        yaw = targetYaw
        pitch = targetPitch
        scale = targetScale
        targetPos.copyInto(pos)
    }

    fun update(ease: Float, anchor: FloatArray, opacityEase:Float=ease) {
        // Rotate along the shortest path.
        yaw += (((targetYaw - yaw + 540f) % 360f + 360f) % 360f - 180f) * ease
        pitch += (targetPitch - pitch) * ease
        scale += (targetScale - scale) * ease
        alpha=MotionPolicy.opacity(alpha,visible,opacityEase)
        if (free) for (i in 0..2) pos[i] += (targetPos[i] - pos[i]) * ease
        else {
            direction(yaw, pitch, pos)
            for (i in 0..2) pos[i] = anchor[i] + pos[i] * dist
        }
        Matrix.setIdentityM(matrix, 0)
        Matrix.translateM(matrix, 0, pos[0], pos[1], pos[2])
        Matrix.rotateM(matrix, 0, yaw, 0f, 1f, 0f)
        Matrix.rotateM(matrix, 0, pitch, 1f, 0f, 0f)
        // Opacity never changes the spatial plane or cursor intersection.
        Matrix.scaleM(matrix, 0, scale, scale, scale)
    }

    /** Where the ray hits the panel plane (x, y within the panel and distance along the ray); false if behind. */
    fun intersect(origin: FloatArray, dir: FloatArray, out: FloatArray): Boolean {
        val s = scale * scale // columns are scaled: transpose / s = inverse
        // Intersect the rendered plane; opacity does not affect geometry.
        val x = origin[0] - matrix[12]
        val y = origin[1] - matrix[13]
        val z = origin[2] - matrix[14]
        fun local(c: Int, a: Float, b: Float, d: Float) = (matrix[c] * a + matrix[c + 1] * b + matrix[c + 2] * d) / s
        val dz = local(8, dir[0], dir[1], dir[2])
        if (dz * scale > -0.05f) return false
        val t = -local(8, x, y, z) / dz
        if (t <= 0f) return false
        out[0] = local(0, x, y, z) + local(0, dir[0], dir[1], dir[2]) * t
        out[1] = local(4, x, y, z) + local(4, dir[0], dir[1], dir[2]) * t
        out[2] = t
        return true
    }

    companion object {
        fun direction(yaw: Float, pitch: Float, out: FloatArray) {
            val a = Math.toRadians(yaw.toDouble())
            val b = Math.toRadians(pitch.toDouble())
            out[0] = (-Math.sin(a) * Math.cos(b)).toFloat()
            out[1] = Math.sin(b).toFloat()
            out[2] = (-Math.cos(a) * Math.cos(b)).toFloat()
        }
    }
}
