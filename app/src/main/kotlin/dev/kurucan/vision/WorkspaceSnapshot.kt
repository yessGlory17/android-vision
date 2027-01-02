package dev.kurucan.vision

import kotlin.math.pow

/** Session-independent layout metadata. No browsing history, credentials or chat contents. */
data class SavedMonitor(
    val placement:WindowPlacement, val slot:Int, val scale:Float,
    val facingYaw:Float, val facingPitch:Float, val chatWeb:Boolean=false,
) {
    val component get()=placement.component
    fun valid()=placement.valid() && slot in 1..3 &&
        scale.isFinite() && scale in .1f..9f &&
        facingYaw.isFinite() && facingYaw in -180f..180f &&
        facingPitch.isFinite() && facingPitch in -80f..80f &&
        (!chatWeb || ChatBrowser.allowed(component.substringBefore('/'))) &&
        (component!=DesktopProfile.COMPONENT || (!chatWeb && placement.width==DesktopProfile.WIDTH && placement.height==DesktopProfile.HEIGHT))
}

data class WorkspaceSnapshot(
    val monitors:List<SavedMonitor>, val focusedSlot:Int=0,
    val arc:Boolean=false,val arcYaw:Float=0f,val arcPitch:Float=0f,
    val arcBend:Int=-1,val arcTilt:Float=arcPitch,
) {
    fun valid()=monitors.size in 1..3 && monitors.all { it.valid() } &&
        monitors.map { it.component }.distinct().size==monitors.size &&
        monitors.map { it.slot }.distinct().size==monitors.size &&
        (focusedSlot==0 || monitors.any { it.slot==focusedSlot && !it.placement.minimized }) &&
        arcYaw.isFinite() && arcYaw in -180f..180f && arcPitch.isFinite() && arcPitch in -30f..30f &&
        GroupErgonomics.validBend(arcBend) && arcTilt.isFinite() && arcTilt in -45f..45f
    fun canRestore(installed:Set<String>,running:Set<String>) =
        valid() && WorkspacePlan.canRestore(monitors.map { it.placement },installed,running)
    companion object {
        fun legacy(entries:List<WindowPlacement>):WorkspaceSnapshot? {
            val m=entries.mapIndexed { i,e ->
                SavedMonitor(e,i+1,(e.distance/2f).pow(.85f),e.yaw,e.pitch)
            }
            return WorkspaceSnapshot(m,m.lastOrNull { !it.placement.minimized }?.slot ?: 0).takeIf { it.valid() }
        }
    }
}

/** Reserve saved slots first; additional live windows are kept and get remaining slots. */
object WorkspaceSlots {
    fun assign(snapshot:WorkspaceSnapshot,live:Map<String,Int>):Map<String,Int> {
        val result=linkedMapOf<String,Int>()
        snapshot.monitors.forEach { result[it.component]=it.slot }
        live.forEach { (component,slot) ->
            if(component !in result && slot in 1..3 && slot !in result.values) result[component]=slot
        }
        live.keys.forEach { component ->
            if(component !in result) {
                val slot=MonitorSlots.next(result.values)
                if(slot>0) result[component]=slot
            }
        }
        return result
    }
}
