package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9CommandHistoryTest{
 @Test fun privateAndBounded(){val h=V9CommandHistory();repeat(25){h.record("abra Chrome",it.toLong())};assertEquals(20,h.snapshot().size);h.record("pesquise assunto privado",26);assertEquals("Pesquisa no navegador",h.snapshot().first().title);assertFalse(h.snapshot().any{it.title.contains("privado")});h.clear();assertTrue(h.snapshot().isEmpty())}
 @Test fun unknownIgnored(){val h=V9CommandHistory();h.record("texto aleatorio",0);assertTrue(h.snapshot().isEmpty())}
}
