package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9ChatHistoryTest {
    @Test fun boundedTranscript(){val h=V9ChatHistory();repeat(25){h.add("Pergunta $it","Resposta $it")};assertEquals(20,h.size);assertEquals("Pergunta 5",h.get(0)?.question);assertEquals("Resposta 24",h.get(19)?.answer)}
    @Test fun duplicatesAndEmptyIgnored(){val h=V9ChatHistory();h.add("","x");h.add("Oi","Olá");h.add("Oi","Olá");assertEquals(1,h.size);h.clear();assertEquals(0,h.size)}
}
