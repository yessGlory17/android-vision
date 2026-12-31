package dev.kurucan.vision

/** Explicitly opted-in, bounded context in service memory. No local database. */
class ConversationBuffer(private val enabled: Boolean) {
    data class Exchange(val question: String, val answer: String)
    private val exchanges = ArrayDeque<Exchange>()
    fun snapshot(): List<Exchange> = if (enabled) exchanges.toList() else emptyList()
    fun remember(question: String, answer: String) {
        if (!enabled || question.isBlank() || answer.isBlank()) return
        exchanges.addLast(Exchange(question.take(1000), answer.take(1500)))
        while (exchanges.size > 2) exchanges.removeFirst()
    }
    fun clear() = exchanges.clear()
}
