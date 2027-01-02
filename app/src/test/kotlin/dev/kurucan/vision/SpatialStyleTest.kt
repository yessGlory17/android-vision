package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class SpatialStyleTest {
    @Test fun menuPagesPreserveAllActions() {
        for(n in 0..25) {
            val pages=SpatialStyle.pages(n)
            val all=(0 until pages).flatMap { SpatialStyle.range(n,it).toList() }
            assertEquals((0 until n).toList(),all)
            assertTrue((0 until pages).all { SpatialStyle.range(n,it).count()<=5 })
        }
    }
    @Test fun pageIndexIsBounded() {
        assertEquals(listOf(0,1,2,3,4),SpatialStyle.range(8,-1).toList())
        assertEquals(listOf(5,6,7),SpatialStyle.range(8,99).toList())
    }
    @Test fun paletteIsIndependentAndNormalized() {
        val original=SpatialStyle.surface().copyOf()
        val a=SpatialStyle.surface();a[0]=1f
        assertArrayEquals(original,SpatialStyle.surface(),0f)
        assertTrue(listOf(SpatialStyle.surface(),SpatialStyle.control(),SpatialStyle.selected(),SpatialStyle.accent()).all { c -> c.size==4 && c.all { it in 0f..1f } })
    }
}
