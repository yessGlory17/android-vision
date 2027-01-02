package dev.kurucan.vision

/** Bounded local counts of explicitly selected animations, not inferred emotions. */
object V9BehaviorMemory {
    fun record(previous:Map<String,Int>,id:String):Map<String,Int>{
        if(!id.matches(Regex("[a-z0-9_]{1,64}"))||id=="idle")return previous
        val next=previous.toMutableMap()
        next[id]=((next[id]?:0).coerceIn(0,999)+1).coerceAtMost(1000)
        return next.entries.sortedWith(compareByDescending<Map.Entry<String,Int>>{it.value}.thenBy{it.key}).take(40).associate{it.key to it.value}
    }
    /** Small bounded boost; never turns a forbidden action into an eligible one. */
    fun boost(count:Int):Int=when(count){in 3..5->1;in 6..11->2;in 12..1000->3;else->0}
    fun weighted(base:Int,count:Int):Int=if(base<=0)0 else base+boost(count)
    fun ranked(counts:Map<String,Int>,available:Set<String>):List<String> =
        counts.entries.filter{it.key in available&&it.value>0}.sortedWith(compareByDescending<Map.Entry<String,Int>>{it.value}.thenBy{it.key}).map{it.key}
}
