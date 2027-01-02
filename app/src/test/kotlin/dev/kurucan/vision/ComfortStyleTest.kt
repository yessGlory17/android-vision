package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class ComfortStyleTest {
    @Test fun secondaryChromeOnlyActiveOrHeld() {
        assertFalse(SpatialStyle.chromeVisible(false,false))
        assertTrue(SpatialStyle.chromeVisible(true,false))
        assertTrue(SpatialStyle.chromeVisible(false,true))
    }
    @Test fun dockKeepsThreeOpenWindowsBeforeFavorites() {
        assertEquals(listOf("c","b","a","d"),LauncherModel.dock(listOf("a","b","c","d","e"),setOf("d","e"),listOf("c","b","a"),4))
    }
    @Test fun paletteArraysAreIndependent() {
        val c=SpatialStyle.surface();c[0]=1f
        assertNotEquals(1f,SpatialStyle.surface()[0])
    }
}
