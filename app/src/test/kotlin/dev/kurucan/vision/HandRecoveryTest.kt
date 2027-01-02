package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class HandRecoveryTest {
    @Test fun lossLatchesUntilExplicitRetryAndOpenHand() {
        val r = HandRecovery()
        r.tick(0,true,false,true,false,false)
        r.tick(1499,true,false,true,false,false)
        assertFalse(r.active)
        r.tick(1500,true,false,true,false,false)
        assertTrue(r.active)
        r.tick(2100,true,false,true,true,true)
        assertTrue(r.active)
        r.enableGaze()
        assertTrue(r.fullGaze)
        r.retry(3000)
        r.tick(3000,true,false,true,true,true)
        r.tick(3549,true,false,true,true,true)
        assertTrue(r.active)
        r.tick(3550,true,false,true,true,true)
        assertFalse(r.active)
    }
    @Test fun simulationExpiresButRecoveryStays() {
        val r = HandRecovery()
        r.simulate(100)
        assertTrue(r.simulated(15099))
        assertFalse(r.simulated(15100))
        r.tick(15100,true,false,true,true,true)
        assertTrue(r.active)
        r.retry(16000)
        r.tick(28000,true,false,true,false,false)
        assertTrue(r.active)
        assertFalse(r.retryPending)
    }
    @Test fun mouseAndMonoAreIndependent() {
        val r=HandRecovery()
        r.tick(0,true,true,false,false,false)
        r.tick(3000,true,true,false,false,false)
        assertFalse(r.active)
        r.simulate(4000)
        r.tick(4100,false,false,true,false,false)
        assertFalse(r.active)
        assertFalse(r.simulated(4100))
    }
}
