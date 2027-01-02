package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class DragPlacementTest {
    @Test fun dockMovesAndClamps() {
        assertEquals(DragPlacement.Bearing(20f,-10f),DragPlacement.dock(0f,-25f,20f,15f))
        assertEquals(-170f,DragPlacement.dock(170f,-25f,20f,0f).yaw,0f)
        assertEquals(45f,DragPlacement.dock(0f,0f,0f,90f).pitch,0f)
        assertEquals(-55f,DragPlacement.dock(0f,0f,0f,-90f).pitch,0f)
    }
    @Test fun facingRetainsOffset() {
        assertEquals(40f,DragPlacement.windowFacing(20f,10f,30f),0f)
        assertEquals(-165f,DragPlacement.windowFacing(175f,170f,-170f),0f)
        assertEquals(15f,DragPlacement.windowPitch(5f,-5f,5f),0f)
    }
}
