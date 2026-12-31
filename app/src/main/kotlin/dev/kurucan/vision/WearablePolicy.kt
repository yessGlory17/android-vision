package dev.kurucan.vision

object WearablePolicy {
    fun validTurns(requested: Int): Int = if (requested in listOf(1, 3, 5)) requested else 1
    fun duration(maxTurns: Int): Long = when (validTurns(maxTurns)) {
        5 -> 300_000L
        3 -> 180_000L
        else -> 90_000L
    }
    fun canContinue(turns: Int, maxTurns: Int, now: Long, deadline: Long): Boolean =
        turns in 1 until validTurns(maxTurns) && deadline - now >= 18_000L
}
