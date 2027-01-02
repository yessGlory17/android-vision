package dev.kurucan.vision

/** Angular presets, leaving manually moved windows alone during ordinary arrangement. */
object WorkspaceLayout {
    fun offsets(mode: Int): FloatArray =
        if (mode == 1) floatArrayOf(0f, 34f, -34f, 68f, -68f)
        else floatArrayOf(0f, 49f, -49f, 98f, -98f)
    fun clearance(mode: Int): Float = if (mode == 1) 31f else 42f
}
