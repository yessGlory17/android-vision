package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
class LauncherGridTest {
    @Test fun gridFitsAndCardsNeverOverlap() {
        val slots=(0 until LauncherGrid.CAPACITY).map(LauncherGrid::slot)
        assertEquals(12,slots.distinct().size)
        for((x,y) in slots) {
            assertTrue(abs(x)+LauncherGrid.WIDTH/2<.88f)
            assertTrue(y+LauncherGrid.HEIGHT/2<.42f)
            assertTrue(y-LauncherGrid.HEIGHT/2>-.55f)
        }
        for(i in slots.indices) for(j in i+1 until slots.size) {
            assertTrue(abs(slots[i].first-slots[j].first)>=LauncherGrid.WIDTH ||
                abs(slots[i].second-slots[j].second)>=LauncherGrid.HEIGHT)
        }
    }
    @Test fun pageNavigationWraps() {
        assertEquals(2,LauncherGrid.nextPage(0,-1,3))
        assertEquals(0,LauncherGrid.nextPage(2,3,3))
        assertEquals(0,LauncherGrid.nextPage(0,1,1))
    }
    @Test fun statusDistinguishesFavoriteOpenAndMinimized() {
        assertEquals("★ Fixado",LauncherGrid.status(true,true,true,false,true))
        assertEquals("Minimizado",LauncherGrid.status(true,false,true,true,false))
        assertEquals("Ativo",LauncherGrid.status(false,false,true,false,true))
        assertEquals("Aberto",LauncherGrid.status(false,false,true,false,false))
        assertEquals("★ Favorito",LauncherGrid.status(true,false,false,false,false))
    }
}
