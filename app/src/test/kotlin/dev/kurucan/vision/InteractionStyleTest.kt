package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class InteractionStyleTest {
    @Test fun feedbackIsBoundedAndDistinct() {
        assertEquals(0f,SpatialStyle.feedback(0f,0f),0f)
        assertTrue(SpatialStyle.feedback(1f,0f)>0f)
        assertTrue(SpatialStyle.feedback(1f,1f)<0f)
        assertEquals(SpatialStyle.feedback(1f,1f),SpatialStyle.feedback(9f,9f),0f)
    }
    @Test fun colorsRemainNormalized() {
        for(v in listOf(0f,.1f,.5f,1f)) for(h in listOf(0f,1f)) for(p in listOf(0f,1f))
            assertTrue(SpatialStyle.shade(v,SpatialStyle.feedback(h,p)) in 0f..1f)
    }
    @Test fun dockTilesHaveIndependentHitAreas() {
        assertTrue(SpatialStyle.DOCK_TILE_W<SpatialStyle.DOCK_STEP)
        assertTrue(SpatialStyle.DOCK_TILE_H>.20f)
    }
}
