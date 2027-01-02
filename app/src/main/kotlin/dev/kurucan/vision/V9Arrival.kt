package dev.kurucan.vision

/** A one-shot acknowledgement when an explicit summons reaches its destination. */
class V9Arrival {
    private var pending=false
    fun summon(){pending=true}
    fun cancel(){pending=false}
    fun arrived(rest:Boolean,eligible:Boolean):Boolean{
        val greet=pending&&!rest&&eligible
        pending=false
        return greet
    }
}
