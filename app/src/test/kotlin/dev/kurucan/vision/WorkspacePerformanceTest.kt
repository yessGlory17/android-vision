package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class WorkspacePerformanceTest {
    private val w = WindowPlacement("a/A", 25f,0f,2f,720,1200,1f,false)
    @Test fun limitsAndWorlds() {
        assertTrue(WorkspacePlan.canRestore(listOf(w),setOf("a/A"),emptySet()))
        assertFalse(WorkspacePlan.canRestore(listOf(w),setOf("a/A"),setOf("b/B","c/C","d/D")))
        assertFalse(WorkspacePlan.canRestore(listOf(w.copy(distance=Float.NaN)),setOf("a/A"),emptySet()))
        assertEquals(listOf(0,5,4),WorldCatalog.virtual)
        assertEquals(WorldCatalog.LOFT,WorldCatalog.normalize(4))
        assertEquals(3,WorldCatalog.normalize(3))
    }
    @Test fun adaptiveResolutionHasHysteresis() {
        val p=RenderPolicy()
        assertEquals(1.2f,p.scale,.001f)
        p.sample(40,70,0,0)
        assertEquals(1.2f,p.scale,.001f)
        p.sample(40,70,0,0)
        assertEquals(1f,p.scale,.001f)
        p.constrain(0,2)
        assertEquals(.85f,p.scale,.001f)
        repeat(10){p.sample(60,20,0,2)}
        assertEquals(.85f,p.scale,.001f)
        repeat(5){p.sample(60,20,0,0)}
        assertEquals(1f,p.scale,.001f)
    }
}
