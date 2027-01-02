package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9RestPolicyTest{
    @Test fun hysteresis(){val r=V9RestPolicy();assertFalse(r.update(0,40f,true));assertTrue(r.update(1,29f,true));assertTrue(r.update(1000,60f,true));assertFalse(r.update(16000,60f,true))}
    @Test fun userControlCancels(){val r=V9RestPolicy();assertTrue(r.update(0,20f,true));assertFalse(r.update(100,20f,false));assertFalse(r.update(200,40f,true))}
}
