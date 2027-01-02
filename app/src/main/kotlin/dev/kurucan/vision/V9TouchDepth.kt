package dev.kurucan.vision

/** Convert a pinch ratio into a bounded change of floor distance. */
object V9TouchDepth {
    fun distance(initial:Float,ratio:Float):Float{
        if(!initial.isFinite()||!ratio.isFinite()||ratio<=0f)return initial
        return (initial/ratio.coerceIn(.35f,3f)).coerceIn(.9f,6f)
    }
}
