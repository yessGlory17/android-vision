package dev.kurucan.vision

/** Retain the receiving window until key-up; repeats cannot acquire a new owner. */
class KeyOwners<T:Any> {
    private val owners=mutableMapOf<Pair<Int,Int>,T>()
    fun down(device:Int,code:Int,repeat:Int,target:T?):T? {
        val id=device to code
        owners[id]?.let { return it }
        if(repeat!=0 || target==null) return null
        owners[id]=target
        return target
    }
    fun up(device:Int,code:Int):T? = owners.remove(device to code)
    fun release(target:T?=null,send:(T,Int)->Unit) {
        val entries=owners.entries.filter { target==null || it.value===target }.map { it.key to it.value }
        for((id,w) in entries) { owners.remove(id); send(w,id.second) }
    }
}
object MonitorSlots {
    fun next(used:Collection<Int>,limit:Int=3):Int = (1..limit).firstOrNull { it !in used } ?: 0
}
