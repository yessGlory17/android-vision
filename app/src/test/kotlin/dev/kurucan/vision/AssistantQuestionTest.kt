package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class AssistantQuestionTest {
    @Test fun requiresExplicitPrefix() {
        assertNull(AssistantQuestion.extract("Abrir Chrome"))
        assertNull(AssistantQuestion.extract("Não pergunte à IA sobre isso"))
        assertEquals("O que é Kotlin?", AssistantQuestion.extract("Cosmodex, pergunte à IA: O que é Kotlin?"))
        assertEquals("", AssistantQuestion.extract("Pergunte à IA"))
    }
    @Test fun wrapsLongText() {
        val lines = AssistantQuestion.wrap("Uma pergunta com texto\nMais texto", 8)
        assertTrue(lines.all { it.length <= 8 })
        assertTrue(lines.contains("pergunta"))
    }
}
