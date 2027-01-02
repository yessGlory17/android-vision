package dev.kurucan.vision

data class KeyboardPacket(val device:Int,val action:Int,val code:Int,val meta:Int,val repeat:Int,val unicode:Int=0)

/** UI-thread producer, GL-frame consumer. Keyboard and mouse edges share one order. */
data class MousePacket(
    val x:Float, val y:Float, val relative:Boolean, val move:Boolean,
    val buttons:Int, val width:Int, val height:Int, val stereo:Boolean,
    val scrollH:Float=0f, val scrollV:Float=0f, val cancel:Boolean=false,
    val key:KeyboardPacket?=null,
) {
    val idleHover get() = key==null && move && !relative && buttons==0 && scrollH==0f && scrollV==0f && !cancel
    fun compatible(other:MousePacket) = idleHover && other.idleHover &&
        width==other.width && height==other.height && stereo==other.stereo
    companion object {
        fun cancellation() = MousePacket(0f,0f,false,false,0,1,1,false,cancel=true)
        fun keyboard(k:KeyboardPacket) = MousePacket(0f,0f,false,false,0,1,1,false,key=k)
    }
}

class MouseFrameQueue(private val capacity:Int=256) {
    private val queue=ArrayDeque<MousePacket>()
    private var suppressUntilUp=false
    private var hoverRun=0
    private var lastMouseButtons=0
    init { require(capacity>=3) }

    @Synchronized fun offer(p:MousePacket) {
        if(p.cancel) { reset(); return }
        if(p.key==null) lastMouseButtons=p.buttons
        if(suppressUntilUp && p.key==null) {
            if(p.buttons==0) suppressUntilUp=false
            return
        }
        val last=queue.lastOrNull()
        if(last!=null && last.compatible(p)) {
            // Retain first sample after capture/geometry changes, then the freshest absolute sample.
            if(hoverRun>=2) { queue.removeLast(); queue.addLast(p); return }
            hoverRun++
        } else hoverRun=if(p.idleHover) 1 else 0
        if(queue.size>=capacity) {
            queue.clear(); queue.addLast(MousePacket.cancellation())
            hoverRun=0; suppressUntilUp=suppressUntilUp || lastMouseButtons!=0
            return
        }
        queue.addLast(p)
    }
    @Synchronized fun drain():List<MousePacket> {
        if(queue.isEmpty()) return emptyList()
        val result=queue.toList()
        queue.clear(); hoverRun=0
        return result
    }
    @Synchronized fun reset() {
        queue.clear(); queue.addLast(MousePacket.cancellation())
        hoverRun=0; suppressUntilUp=lastMouseButtons!=0
    }
}
