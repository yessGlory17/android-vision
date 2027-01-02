package dev.kurucan.vision

/** Compositor acquisition cadence only; never suspends or resizes app displays. */
object MonitorBudget {
    fun intervalMs(enabled:Boolean, visible:Boolean, priority:Boolean, heat:Int, lowMemory:Boolean):Long {
        if(priority || (!enabled && heat<2 && !lowMemory)) return 0L
        if(!visible) return if(heat>=2 || lowMemory) 100L else 67L
        return when {
            heat>=2 || lowMemory -> 67L
            heat==1 -> 50L
            else -> 33L
        }
    }
    /** An upper-bound illustrative allocation for three RGBA color buffers, not measured RAM. */
    fun rgbaTripleBytes(width:Int,height:Int):Long =
        width.coerceAtLeast(0).toLong()*height.coerceAtLeast(0)*4L*3L
}
data class DeviceMemory(val available:Long=0L,val total:Long=0L,val low:Boolean=false) {
    val known get()=total>0L
    val usedPercent get()=if(known) ((1.0-available.toDouble()/total)*100).toInt().coerceIn(0,100) else 0
}
