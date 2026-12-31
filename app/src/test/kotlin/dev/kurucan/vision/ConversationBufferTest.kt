package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class ConversationBufferTest {
    @Test fun optInAndBoundedContext() {
        val off = ConversationBuffer(false)
        off.remember("q", "a")
        assertTrue(off.snapshot().isEmpty())
        val on = ConversationBuffer(true)
        on.remember("first", "a")
        on.remember("second", "b".repeat(1600))
        on.remember("third", "c")
        assertEquals(listOf("second", "third"), on.snapshot().map { it.question })
        assertEquals(1500, on.snapshot().first().answer.length)
        on.clear()
        assertTrue(on.snapshot().isEmpty())
    }
    @Test fun extendedSessionIsBounded() {
        assertEquals(300_000L, WearablePolicy.duration(5))
        assertTrue(WearablePolicy.canContinue(4, 5, 100_000L, 300_000L))
        assertFalse(WearablePolicy.canContinue(5, 5, 100_000L, 300_000L))
        assertFalse(WearablePolicy.canContinue(1, 99, 100_000L, 300_000L))
    }
}
