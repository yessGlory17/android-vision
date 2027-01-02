package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class WorkspaceSnapshotTest {
    private fun m(component:String,slot:Int,min:Boolean=false)=SavedMonitor(
        WindowPlacement(component,15f,0f,2f,1200,720,1f,min),slot,1f,15f,0f)
    @Test fun migrationPreservesOrderAndFocus() {
        val old=listOf(m("com.a/Main",1).placement,m("com.b/Main",2,true).placement)
        val snapshot=WorkspaceSnapshot.legacy(old)!!
        assertTrue(snapshot.valid())
        assertEquals(listOf(1,2),snapshot.monitors.map { it.slot })
        assertEquals(1,snapshot.focusedSlot)
        assertTrue(snapshot.monitors[1].placement.minimized)
        assertFalse(snapshot.arc)
    }
    @Test fun rejectsBadFocusDuplicatesAndNonfiniteValues() {
        val a=m("com.a/Main",1); val b=m("com.b/Main",2,true)
        assertFalse(WorkspaceSnapshot(listOf(a,b),2).valid())
        assertFalse(WorkspaceSnapshot(listOf(a,b.copy(slot=1))).valid())
        assertFalse(WorkspaceSnapshot(listOf(a.copy(scale=Float.NaN))).valid())
        assertFalse(WorkspaceSnapshot(listOf(a,a.copy(slot=2))).valid())
        assertFalse(WorkspaceSnapshot(listOf(a.copy(chatWeb=true))).valid())
    }
    @Test fun reservesSavedSlotsWithoutClosingOtherWindows() {
        val a=m("com.a/Main",3);val b=m("com.b/Main",1)
        val snapshot=WorkspaceSnapshot(listOf(a,b),3,true,5f,2f)
        val current=mapOf("com.a/Main" to 1,"com.c/Main" to 3)
        assertEquals(mapOf("com.a/Main" to 3,"com.b/Main" to 1,"com.c/Main" to 2),WorkspaceSlots.assign(snapshot,current))
        assertTrue(snapshot.canRestore(setOf("com.a/Main","com.b/Main"),current.keys))
        assertFalse(snapshot.canRestore(setOf("com.a/Main","com.b/Main"),current.keys+"com.d/Main"))
    }
    @Test fun desktopRequiresItsFixedResolution() {
        val base=m(DesktopProfile.COMPONENT,1)
        assertFalse(base.valid())
        val desktop=base.copy(placement=base.placement.copy(width=1920,height=1080))
        assertTrue(WorkspaceSnapshot(listOf(desktop),1).valid())
    }
}
