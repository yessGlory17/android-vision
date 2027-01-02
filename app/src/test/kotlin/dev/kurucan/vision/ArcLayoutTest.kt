package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.atan

class ArcLayoutTest {
    @Test fun contiguousAndCentered() {
        val widths=listOf(1.2f,2.1f,1.4f)
        val p=ArcLayout.compute(widths,2.2f,1.1f)
        val h=widths.mapIndexed { i,w -> Math.toDegrees(atan(w*p[i].scale/4.4).toDouble()).toFloat() }
        assertEquals(1.6f,p[1].offset-h[1]-(p[0].offset+h[0]),.001f)
        assertEquals(1.6f,p[2].offset-h[2]-(p[1].offset+h[1]),.001f)
        assertEquals(0f,p[0].offset-h[0]+p[2].offset+h[2],.001f)
    }
    @Test fun largePanelsAreBounded() {
        val p=ArcLayout.compute(listOf(8f),2.2f,1.1f).single()
        assertEquals(0f,p.offset,.001f)
        assertTrue(p.scale<1f)
        assertTrue(ArcLayout.compute(emptyList(),2f,1f).isEmpty())
    }
    @Test fun browserAllowlist() {
        assertTrue(ChatBrowser.allowed("com.android.chrome"))
        assertFalse(ChatBrowser.allowed("com.example.untrusted"))
    }
}
