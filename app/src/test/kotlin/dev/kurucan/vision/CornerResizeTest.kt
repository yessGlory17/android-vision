package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class CornerResizeTest {
    @Test fun mouseFreeResizeAndAnchor() {
        val s=CornerResize.free(1f,.8f,.3f,.1f,false)
        assertEquals(1.3f,s.w,.001f)
        assertEquals(.9f,s.h,.001f)
        val c=CornerResize.centerOffset(1f,.8f,s.w,s.h)
        assertEquals(.15f,c.w,.001f)
        assertEquals(-.05f,c.h,.001f)
        assertEquals(-.5f,c.w-s.w/2,.001f)
        assertEquals(.4f,c.h+s.h/2,.001f)
    }
    @Test fun desktopAspectAndLimits() {
        val s=CornerResize.proportional(1.6f,.9f,5f,5f,.5f,2f)
        assertEquals(3.2f,s.w,.001f)
        assertEquals(1.8f,s.h,.001f)
        assertEquals(16f/9f,s.w/s.h,.001f)
        val small=CornerResize.proportional(1.6f,.9f,-10f,-10f,.5f,2f)
        assertEquals(.8f,small.w,.001f)
    }
}
