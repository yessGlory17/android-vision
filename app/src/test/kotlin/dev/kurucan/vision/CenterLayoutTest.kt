package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class CenterLayoutTest {
    @Test fun tilesHaveGapAndFitPanel() {
        assertTrue(2*SpatialStyle.CENTER_COL>SpatialStyle.CENTER_TILE_W)
        assertTrue(SpatialStyle.CENTER_COL+SpatialStyle.CENTER_TILE_W/2<SpatialStyle.CENTER_W/2)
        assertTrue(SpatialStyle.centerRow(0)-SpatialStyle.centerRow(1)>SpatialStyle.CENTER_TILE_H)
        assertTrue(SpatialStyle.centerRow(2)-SpatialStyle.CENTER_TILE_H/2>-.15f)
    }
}
