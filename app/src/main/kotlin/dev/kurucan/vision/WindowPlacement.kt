package dev.kurucan.vision

/** A saved layout is relative to the launcher direction, not an old ARCore coordinate system. */
data class WindowPlacement(val component: String, val yaw: Float, val pitch: Float, val distance: Float,
    val width: Int, val height: Int, val size: Float, val minimized: Boolean) {
    fun valid() = component.length in 3..512 && '/' in component &&
        yaw.isFinite() && yaw in -180f..180f && pitch.isFinite() && pitch in -80f..80f &&
        distance.isFinite() && distance in 0.5f..12f && width in 400..2000 && height in 400..2000 &&
        size.isFinite() && size in 0.5f..2.5f
}
object WorkspacePlan {
    fun canRestore(entries: List<WindowPlacement>, installed: Set<String>, running: Set<String>): Boolean =
        entries.isNotEmpty() && entries.size <= 3 && entries.all { it.valid() && it.component in installed } &&
            entries.map { it.component }.distinct().size == entries.size &&
            (running + entries.map { it.component }).size <= 3
}
