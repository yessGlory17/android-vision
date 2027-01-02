package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class CommandSearchTest {
    private val items=listOf(CommandSearch.Item("g","Agrupar monitores","arco curvo","Sistema"),
        CommandSearch.Item("f","Modo concentração","foco","Sistema"),
        CommandSearch.Item("m","Monitor 2 · Chrome","tela","Monitor"),
        CommandSearch.Item("a","Chrome","com.android.chrome","Aplicativo"))
    @Test fun accentInsensitiveAndMultipleTokens() {
        assertEquals(listOf("f"),CommandSearch.search(items,"concentracao").map { it.id })
        assertEquals(listOf("g"),CommandSearch.search(items,"arco MONITORES").map { it.id })
    }
    @Test fun exactTitlesRankBeforePartialMatches() {
        assertEquals(listOf("a","m"),CommandSearch.search(items,"chrome").map { it.id })
        assertTrue(CommandSearch.search(items,"rm -rf").isEmpty())
    }
    @Test fun blankAndBounds() {
        assertEquals(items,CommandSearch.search(items," "))
        assertEquals(0,CommandSearch.select(5,0))
        assertEquals(3,CommandSearch.select(99,4))
        assertEquals(1,CommandSearch.page(5))
    }
    @Test fun queryIsBoundedAndUnicodeSafe() {
        assertEquals("á",CommandSearch.append("",225))
        assertEquals("a",CommandSearch.erase("a😀"))
        assertEquals("a",CommandSearch.append("a",10))
        val full="a".repeat(CommandSearch.LIMIT)
        assertEquals(full,CommandSearch.append(full,98))
    }
}
