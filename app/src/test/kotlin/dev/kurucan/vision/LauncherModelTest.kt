package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class LauncherModelTest {
    @Test fun filtersAndPins() {
        val installed = listOf("a/A", "b/B", "c/C")
        val pins = setOf("a/A", "c/C")
        assertEquals(listOf("a/A", "c/C"), LauncherModel.visible(installed, pins, emptyList(), LauncherModel.Filter.FAVORITES))
        assertEquals(listOf("b/B"), LauncherModel.visible(installed, pins, listOf("b/B", "missing"), LauncherModel.Filter.RUNNING))
        assertEquals(setOf("c/C"), LauncherModel.toggle(pins, "a/A"))
        assertEquals(setOf("a/A", "b/B", "c/C"), LauncherModel.toggle(pins, "b/B"))
        assertEquals(listOf("b/B", "a/A", "c/C"), LauncherModel.dock(installed, pins, listOf("b/B", "a/A")))
    }
    @Test fun nearbyPagesAreBounded() {
        assertEquals(listOf(0,1), LauncherModel.nearbyPages(0, 9).toList())
        assertEquals(listOf(3,4,5), LauncherModel.nearbyPages(4, 9).toList())
        assertEquals(listOf(7,8), LauncherModel.nearbyPages(8, 9).toList())
        assertTrue(LauncherModel.nearbyPages(0,0).isEmpty())
    }
}
