package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class S24ProfileTest {
    @Test fun autoCeilingAndFastResponse() {
        val p=RenderPolicy()
        p.tune(true)
        assertEquals(1f,p.scale,.001f)
        repeat(10) { p.sample(60,16,0,0) }
        assertEquals(1f,p.scale,.001f)
        p.sample(42,60,0,0)
        assertEquals(.85f,p.scale,.001f)
        p.constrain(0,2)
        assertEquals(.70f,p.scale,.001f)
        repeat(7) { p.sample(60,16,0,0) }
        assertEquals(.70f,p.scale,.001f)
        p.sample(60,16,0,0)
        assertEquals(.85f,p.scale,.001f)
    }
    @Test fun qualityAndEconomy() {
        val p=RenderPolicy()
        p.tune(true)
        repeat(3) { p.sample(60,16,1,0) }
        assertEquals(1.15f,p.scale,.001f)
        p.constrain(2,0)
        assertEquals(.85f,p.scale,.001f)
        p.tune(false)
        assertEquals(1.2f,p.scale,.001f)
    }
}
