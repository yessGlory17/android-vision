package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class MenuNavigationTest {
    @Test fun emptyAndUnselectedAreSafe() {
        assertEquals(-1,MenuNavigation.move(-1,0,1))
        assertEquals(0,MenuNavigation.move(-1,5,1))
        assertEquals(4,MenuNavigation.move(-1,5,-1))
    }
    @Test fun crossesPagesAndClamps() {
        assertEquals(5,MenuNavigation.move(4,8,1))
        assertEquals(1,MenuNavigation.page(5))
        assertEquals(7,MenuNavigation.move(7,8,1))
        assertEquals(0,MenuNavigation.move(0,8,-1))
        assertEquals(5,MenuNavigation.first(8,1))
    }
}
