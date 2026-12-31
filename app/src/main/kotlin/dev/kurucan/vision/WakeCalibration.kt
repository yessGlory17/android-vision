package dev.kurucan.vision

/** Local calibration scores, not speaker authentication or statistical accuracy guarantees. */
object WakeCalibration {
    fun limit(base: Double, sensitivity: Int): Double = when (sensitivity.coerceIn(0, 2)) {
        0 -> (base * 0.82).coerceAtLeast(0.30)
        2 -> (base * 1.10).coerceAtMost(0.94)
        else -> base
    }
    fun waitMs(remaining: Long): Long = (remaining - 18_000L).coerceIn(0L, 120_000L)
    data class Trial(val expected: Boolean, val accepted: Boolean)
    class Results {
        private val trials = mutableListOf<Trial>()
        fun add(expected: Boolean, accepted: Boolean) {
            trials.add(Trial(expected, accepted))
            if (trials.size > 100) trials.removeAt(0)
        }
        val positives get() = trials.count { it.expected }
        val negatives get() = trials.count { !it.expected }
        val hits get() = trials.count { it.expected && it.accepted }
        val falseTriggers get() = trials.count { !it.expected && it.accepted }
        fun clear() = trials.clear()
        fun description(): String = "Testes manuais: $hits/$positives ativações esperadas · $falseTriggers/$negatives falsos disparos"
    }
}
