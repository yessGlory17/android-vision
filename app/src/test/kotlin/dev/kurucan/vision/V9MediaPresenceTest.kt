package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9MediaPresenceTest {
    @Test fun briefSilenceDoesNotInterruptDance(){val m=V9MediaPresence();assertFalse(m.sample(0,true,false));assertTrue(m.sample(750,true,false));assertTrue(m.sample(1500,false,false));assertFalse(m.sample(2250,false,false))}
    @Test fun speechNeverStartsDance(){val m=V9MediaPresence();assertFalse(m.sample(0,true,true));assertFalse(m.sample(1000,true,false));assertFalse(m.sample(2000,true,false));assertTrue(m.sample(2750,true,false))}
}
