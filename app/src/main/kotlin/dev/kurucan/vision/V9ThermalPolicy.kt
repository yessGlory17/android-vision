package dev.kurucan.vision

/** Extra companion budget; never overrides the device's existing thermal safety guard. */
object V9ThermalPolicy {
    data class Budget(val preview:Boolean,val dissolve:Boolean,val routine:Boolean,val dance:Boolean,val mediaPollMs:Long)
    fun budget(heat:Int,lowMemory:Boolean):Budget=when{
        heat>=2||lowMemory->Budget(false,false,false,false,2500L)
        heat==1->Budget(true,false,true,true,1500L)
        else->Budget(true,true,true,true,750L)
    }
}
