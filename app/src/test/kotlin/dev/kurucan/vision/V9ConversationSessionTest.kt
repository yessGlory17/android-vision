package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9ConversationSessionTest {
    @Test fun boundedTurns(){val s=V9ConversationSession();assertFalse(s.next(0));s.start(100);repeat(5){assertTrue(s.next(200))};assertFalse(s.next(201))}
    @Test fun deadlineAndStop(){val s=V9ConversationSession();s.start(100);assertFalse(s.next(120100));s.start(200);s.stop();assertFalse(s.next(201))}
}
