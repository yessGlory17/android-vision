package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class SpatialMouseTest {
    private val w=2400; private val h=1080
    @Test fun buttonPacketsNeverMoveAndEdgesAreUnique() {
        val m=SpatialMouse()
        m.update(1200f,540f,false,true,0,w,h,true)
        assertTrue(m.update(100f,80f,false,false,1,w,h,true).press)
        assertEquals(0f,m.x,.0001f); assertEquals(0f,m.y,.0001f)
        assertFalse(m.update(999f,400f,false,false,1,w,h,true).press)
        assertTrue(m.update(2300f,100f,false,false,0,w,h,true).release)
        assertEquals(0f,m.x,.0001f); assertEquals(0f,m.y,.0001f)
        assertFalse(m.update(0f,0f,false,false,0,w,h,true).release)
        assertTrue(m.update(0f,0f,false,false,2,w,h,true).home)
        assertFalse(m.update(100f,100f,false,false,2,w,h,true).home)
        assertTrue(m.update(0f,0f,false,false,4,w,h,true).hands)
        assertEquals(0f,m.x,.0001f)
    }
    @Test fun smallJitterDoesNotBecomeDragOrReleaseJump() {
        val m=SpatialMouse()
        m.update(1200f,540f,false,true,0,w,h,true)
        m.update(1200f,540f,false,false,1,w,h,true)
        assertFalse(m.update(1203f,542f,false,true,1,w,h,true).moved)
        assertFalse(m.dragging)
        m.update(1203f,542f,false,false,0,w,h,true)
        assertEquals(0f,m.x,.0001f)
        assertFalse(m.update(1203f,542f,false,true,0,w,h,true).moved)
        assertTrue(m.update(1213f,542f,false,true,0,w,h,true).moved)
        assertEquals(10f/w*2f*.92f,m.x,.0001f)
    }
    @Test fun intentionalDragStartsImmediatelyAtThreshold() {
        val m=SpatialMouse()
        m.update(1200f,540f,false,true,0,w,h,true)
        m.update(1200f,540f,false,false,1,w,h,true)
        m.update(1202f,540f,false,true,1,w,h,true)
        val drag=m.update(1206f,540f,false,true,1,w,h,true)
        assertTrue(drag.moved); assertTrue(m.dragging)
        assertEquals(6f/w*2f*.92f,m.x,.0001f)
        m.update(1220f,550f,false,true,1,w,h,true)
        val x=m.x
        assertTrue(m.update(1f,1f,false,false,0,w,h,true).release)
        assertEquals(x,m.x,.0001f)
        assertFalse(m.dragging)
    }
    @Test fun relativeCaptureAndAbsoluteFallbackDoNotTeleport() {
        val m=SpatialMouse()
        m.update(1200f,540f,false,true,0,w,h,true)
        m.update(80f,-80f,true,true,0,w,h,true)
        val x=m.x; val y=m.y
        m.update(10f,1000f,false,true,0,w,h,true)
        assertEquals(x,m.x,.0001f);assertEquals(y,m.y,.0001f)
        m.update(20f,1000f,false,true,0,w,h,true)
        assertTrue(m.x>x)
        m.update(99999f,-99999f,true,true,0,w,h,true)
        assertEquals(.92f,m.x,.001f); assertEquals(.78f,m.y,.001f)
        m.clear(); assertFalse(m.active)
    }
    @Test fun firstClickWithoutHoverInitializesAtActualLocation() {
        val m=SpatialMouse()
        assertFalse(m.update(0f,0f,false,false,0,w,h,true).press)
        assertFalse(m.active)
        assertTrue(m.update(1800f,270f,false,false,1,w,h,true).press)
        assertEquals(.46f,m.x,.0001f);assertEquals(.39f,m.y,.0001f)
    }
}
