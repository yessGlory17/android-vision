package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class FocusPolicyTest {
    private fun visible(slot:Int,focus:Boolean=false,active:Int=2,cinema:Int=0,min:Boolean=false,home:Boolean=false,scan:Boolean=false)=
        FocusPolicy.visible(min,home,scan,slot,cinema,focus,active)
    @Test fun isolateOnlyActiveAndRestoreAll() {
        assertEquals(listOf(2),(1..3).filter { visible(it,true) })
        assertEquals(listOf(1,2,3),(1..3).filter { visible(it,false) })
        assertEquals(listOf(3),(1..3).filter { visible(it,true,3) })
    }
    @Test fun minimizedHomeAndScanningRemainHidden() {
        assertFalse(visible(2,true,min=true)); assertFalse(visible(2,true,home=true))
        assertFalse(visible(2,true,scan=true)); assertTrue(visible(1,true,0))
    }
    @Test fun cinemaWinsOverFocus() {
        assertEquals(listOf(1),(1..3).filter { visible(it,true,2,1) })
    }
    @Test fun virtualDimmingOnlyAndNoEmptyFocus() {
        assertEquals(.38f,FocusPolicy.dim(false,true,true,false,false),0f)
        assertEquals(0f,FocusPolicy.dim(false,true,false,false,false),0f)
        assertEquals(0f,FocusPolicy.dim(false,true,true,true,false),0f)
        assertEquals(1f,FocusPolicy.dim(true,false,true,false,false),0f)
        assertFalse(FocusPolicy.keepFocus(true,0));assertTrue(FocusPolicy.keepFocus(true,1))
    }
}
