package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class MonitorBudgetTest {
    @Test fun foregroundAlwaysUncappedByWindowBudget() {
        for(heat in 0..3) for(low in listOf(false,true)) {
            assertEquals(0L,MonitorBudget.intervalMs(true,true,true,heat,low))
            assertEquals(if(heat>=2 || low) 100L else 0L,MonitorBudget.intervalMs(false,false,false,heat,low))
        }
    }
    @Test fun backgroundCadenceTracksPressureWithoutSuspending() {
        assertEquals(33L,MonitorBudget.intervalMs(true,true,false,0,false))
        assertEquals(50L,MonitorBudget.intervalMs(true,true,false,1,false))
        assertEquals(67L,MonitorBudget.intervalMs(true,true,false,2,false))
        assertEquals(67L,MonitorBudget.intervalMs(true,true,false,0,true))
        assertEquals(67L,MonitorBudget.intervalMs(true,false,false,0,false))
        assertEquals(100L,MonitorBudget.intervalMs(true,false,false,2,false))
        assertEquals(100L,MonitorBudget.intervalMs(true,false,false,0,true))
    }
    @Test fun memoryArithmeticAndUnknownReading() {
        assertFalse(DeviceMemory().known)
        assertEquals(75,DeviceMemory(2L*1024*1024*1024,8L*1024*1024*1024,true).usedPercent)
        assertEquals(24883200L,MonitorBudget.rgbaTripleBytes(1920,1080))
    }
}
