package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class VisualHarmonyTest {
    @Test fun virtualWorldsHaveDifferentGrades() {
        val beach=VisualHarmony.grade(WorldCatalog.BEACH)
        val cinema=VisualHarmony.grade(WorldCatalog.CINEMA)
        assertTrue(beach.saturation<cinema.saturation)
        assertTrue(beach.highlight>cinema.highlight)
        assertTrue(beach.saturation in 0f..1f)
    }
    @Test fun cameraAndUnknownAreNeutral() {
        assertEquals(VisualHarmony.Grade(1f,0f),VisualHarmony.grade(WorldCatalog.CAMERA))
        assertEquals(VisualHarmony.Grade(1f,0f),VisualHarmony.grade(-1))
    }
    @Test fun shadowIsBounded() {
        assertTrue(VisualHarmony.SHADOW_ALPHA in 0f..0.45f)
        assertTrue(VisualHarmony.SHADOW_PAD in 0f..0.14f)
    }
}
