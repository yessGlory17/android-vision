package dev.kurucan.vision

/** Component IDs, not app labels, identify installed applications and running windows. */
object LauncherModel {
    enum class Filter { ALL, FAVORITES, RUNNING }
    fun visible(installed: List<String>, pins: Set<String>, running: List<String>, filter: Filter): List<String> =
        when (filter) {
            Filter.ALL -> installed.distinct()
            Filter.FAVORITES -> installed.distinct().filter { it in pins }
            Filter.RUNNING -> running.distinct().filter { it in installed }
        }
    fun dock(installed: List<String>, pins: Set<String>, running: List<String>, limit: Int = 5): List<String> =
        (running.distinct() + installed.filter { it in pins }).distinct().take(limit.coerceAtLeast(0))
    fun toggle(pins: Set<String>, component: String): Set<String> =
        if (component in pins) pins - component else pins + component
    fun nearbyPages(page: Int, count: Int): IntRange =
        if (count <= 0) IntRange.EMPTY else maxOf(0, page.coerceIn(0, count - 1) - 1)..minOf(count - 1, page.coerceIn(0, count - 1) + 1)
}
