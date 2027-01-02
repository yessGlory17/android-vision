package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class TextureRetentionTest {
    @Test fun evictsOldestUnpinnedOnly() {
        assertEquals(listOf(2,4),TextureRetention.evictable(listOf(1,2,3,4,5),setOf(1,3),3))
    }
    @Test fun allowsSoftBudgetWhenAllReferencesAreLive() {
        assertTrue(TextureRetention.evictable(listOf(1,2,3),setOf(1,2,3),1).isEmpty())
        assertTrue(TextureRetention.evictable(listOf(1,2),emptySet(),400).isEmpty())
    }
    @Test fun pressureOverridesDisabledAdaptiveForNonpriorityOnly() {
        assertEquals(100L,MonitorBudget.intervalMs(false,false,false,2,false))
        assertEquals(67L,MonitorBudget.intervalMs(false,true,false,0,true))
        assertEquals(0L,MonitorBudget.intervalMs(false,true,true,2,true))
    }
}
