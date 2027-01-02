package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class DesktopMenuTest {
    @Test fun mainCategoriesKeepMinervaOnFirstPage() {
        assertEquals(5,DesktopMenu.root.size)
        assertEquals(6,DesktopMenu.system.size)
        assertEquals(DesktopMenu.Action.MINERVA,DesktopMenu.root.first())
        assertTrue(DesktopMenu.Action.SEARCH in DesktopMenu.system)
        assertEquals(5,DesktopMenu.organize.size)
        assertEquals(5,3+DesktopMenu.windowTail.size)
        assertTrue(listOf(DesktopMenu.root,DesktopMenu.system,DesktopMenu.organize,DesktopMenu.windowTail).all { it.distinct().size==it.size })
    }
    @Test fun layoutOptionsRemainAvailableWithoutGroup() {
        assertTrue(DesktopMenu.Action.SAVED in DesktopMenu.layout(false))
        assertTrue(DesktopMenu.Action.SNAP in DesktopMenu.layout(false))
        assertFalse(DesktopMenu.Action.DEPTH in DesktopMenu.layout(false))
        assertTrue(DesktopMenu.Action.DEPTH in DesktopMenu.layout(true))
        assertTrue(DesktopMenu.Action.ERGONOMICS in DesktopMenu.layout(true))
    }
    @Test fun allActionsReachableFromCategories() {
        val reachable=DesktopMenu.root+DesktopMenu.system+DesktopMenu.organize+DesktopMenu.layout(true)+DesktopMenu.windowTail
        assertEquals(DesktopMenu.Action.entries.toSet(),reachable.toSet())
        assertTrue(reachable.groupingBy { it }.eachCount().values.all { it==1 })
    }
}
