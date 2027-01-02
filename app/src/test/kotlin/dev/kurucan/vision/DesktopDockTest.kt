package dev.kurucan.vision

import org.junit.Assert.assertEquals
import org.junit.Test

class DesktopDockTest {
    @Test fun runningWindowsAreFirstAndNoDuplicates() {
        val chrome = "com.android.chrome/.Main"
        val chat = "com.openai.chatgpt/.Main"
        val notes = "com.notes/.Main"
        assertEquals(listOf(notes, chrome, chat), DesktopDock.select(listOf(chat, chrome, notes), listOf(notes, chrome)))
    }
    @Test fun onlyInstalledFavoritesAndLimit() {
        val chat = "com.openai.chatgpt/.Main"
        assertEquals(listOf(chat), DesktopDock.select(listOf(chat, "other/.Main"), emptyList(), 1))
        assertEquals(emptyList<String>(), DesktopDock.select(listOf("other/.Main"), emptyList()))
    }
}
