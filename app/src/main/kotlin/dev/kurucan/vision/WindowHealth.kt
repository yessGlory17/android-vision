package dev.kurucan.vision

/** A single missing task probe can be a transition, not a closed application. */
class WindowHealth {
    private var emptyCount = 0
    fun reset() { emptyCount = 0 }
    fun observe(result: Int?, ageMs: Long, hadContent: Boolean): Boolean {
        if (result != 0 || ageMs < (if (hadContent) 3000L else 12000L)) {
            reset()
            return false
        }
        emptyCount++
        return emptyCount >= 3
    }
}
