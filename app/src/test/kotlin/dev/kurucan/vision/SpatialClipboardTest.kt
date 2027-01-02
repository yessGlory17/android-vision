package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class SpatialClipboardTest {
    @Test fun boundsAndDeduplication() {
        val c=SpatialClipboard()
        assertFalse(c.add(" "));assertFalse(c.add("x".repeat(SpatialClipboard.MAX_LENGTH+1)))
        assertTrue(c.add("pesquisa"));val id=c.entries().single().id
        c.add("produção");c.add("pesquisa")
        assertEquals(2,c.entries().size);assertEquals(id,c.entries().first().id)
    }
    @Test fun capacityAndStableIds() {
        val c=SpatialClipboard()
        c.add("first");val id=c.entries().single().id
        repeat(5){c.add("text"+it)}
        assertEquals(5,c.entries().size);assertNull(c.get(id))
        val newest=c.entries().first();c.remove(newest.id);assertNull(c.get(newest.id))
    }
    @Test fun clearDoesNotReuseIdsAndPreservesExactText() {
        val c=SpatialClipboard();c.add("  linha 1\nlinha 2 😀 ")
        val old=c.entries().single();assertEquals("  linha 1\nlinha 2 😀 ",old.text)
        c.clear();assertTrue(c.entries().isEmpty());c.add("novo");assertNotEquals(old.id,c.entries().single().id)
    }
}
