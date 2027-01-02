package dev.kurucan.vision

/** Evict only unreferenced least-recently-used entries, even above the soft budget. */
object TextureRetention {
    fun evictable(lru:List<Int>,pinned:Set<Int>,budget:Int):List<Int> =
        lru.filter { it !in pinned }.take((lru.size-budget.coerceAtLeast(0)).coerceAtLeast(0))
}
