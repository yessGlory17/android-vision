package dev.kurucan.vision

object AssistantQuestion {
    private val prefix = Regex("^(?:cosmodex[, ]+|link[, ]+)?pergunte\\s+(?:à|a|para a)\\s+(?:ia|inteligência artificial)(?:\\s*[:,?]\\s*|\\s+|$)", RegexOption.IGNORE_CASE)
    fun extract(raw: String): String? {
        val input = raw.trim()
        val match = prefix.find(input) ?: return null
        return input.substring(match.range.last + 1).trim().take(1000)
    }

    fun wrap(text: String, width: Int): List<String> {
        require(width > 0)
        val result = mutableListOf<String>()
        for (paragraph in text.split('\n')) {
            var line = ""
            for (word in paragraph.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }) {
                for (part in word.chunked(width)) {
                    if (line.isNotEmpty() && line.length + part.length + 1 > width) {
                        result.add(line); line = ""
                    }
                    line = if (line.isEmpty()) part else "$line $part"
                }
            }
            result.add(line)
        }
        return result.ifEmpty { listOf("") }
    }
}
