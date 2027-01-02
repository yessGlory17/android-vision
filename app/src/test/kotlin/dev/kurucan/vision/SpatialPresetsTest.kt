package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class SpatialPresetsTest {
    @Test fun activeMonitorRetainedOrMiddleSelected() {
        assertEquals(3,SpatialPresets.preferredSlot(listOf(1,2,3),3))
        assertEquals(2,SpatialPresets.preferredSlot(listOf(3,1,2),null))
        assertNull(SpatialPresets.preferredSlot(emptyList(),1))
    }
    @Test fun presetsHaveDistinctModesAndGeometry() {
        val code=SpatialPresets.Kind.CODE; val production=SpatialPresets.Kind.PRODUCTION
        assertEquals(0,code.bend);assertEquals(30,production.bend)
        assertTrue(SpatialPresets.Kind.READING.isolated)
        assertTrue(SpatialPresets.Kind.MEDIA.cinema)
        assertTrue(SpatialPresets.Kind.entries.all { it.distance in 1.15f..6f && it.scale>0f })
    }
    @Test fun undoRejectsChangedMembershipOrMinimization() {
        val a=mapOf(1 to false,2 to true,3 to false)
        assertTrue(SpatialPresets.sameMembers(a,a.toMap()))
        assertFalse(SpatialPresets.sameMembers(a,a-3))
        assertFalse(SpatialPresets.sameMembers(a,a+(2 to false)))
    }
}
