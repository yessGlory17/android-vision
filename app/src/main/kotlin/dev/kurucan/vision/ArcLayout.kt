package dev.kurucan.vision

import kotlin.math.atan
import kotlin.math.tan

/** Tangent panels with a small angular gap. No display resolution changes. */
object ArcLayout {
    data class Placement(val offset: Float, val scale: Float)
    fun compute(widths: List<Float>, distance: Float, baseScale: Float): List<Placement> {
        if (widths.isEmpty()) return emptyList()
        val d = distance.coerceAtLeast(.6f)
        val gap = 1.6f
        val halfLimit = Math.toRadians(22.0)
        val scales = widths.map { w -> minOf(baseScale, (2.0*d*tan(halfLimit)/w.coerceAtLeast(.1f)).toFloat()) }
        val halves = widths.mapIndexed { i,w -> Math.toDegrees(atan(w.coerceAtLeast(.1f)*scales[i]/(2.0*d))).toFloat() }
        var edge = -(halves.sum() * 2f + gap * (widths.size-1)) / 2f
        return halves.mapIndexed { i,h ->
            val center = edge + h
            edge += 2*h + gap
            Placement(center, scales[i])
        }
    }
}
