package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class WorkspaceLayoutTest {
    @Test fun presetsAreSymmetricAndDistinct() {
        for (mode in 0..1) {
            val offsets = WorkspaceLayout.offsets(mode)
            assertEquals(0f, offsets[0], 0.001f)
            assertEquals(offsets[1], -offsets[2], 0.001f)
            assertTrue(offsets[1] > WorkspaceLayout.clearance(mode))
        }
        assertTrue(WorkspaceLayout.offsets(0)[1] > WorkspaceLayout.offsets(1)[1])
    }
}
