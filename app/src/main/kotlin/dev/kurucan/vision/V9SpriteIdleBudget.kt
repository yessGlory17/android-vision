package dev.kurucan.vision

/** Reclaim unused sprite pages once per hidden interval, immediately under RAM pressure. */
class V9SpriteIdleBudget {
    private var hiddenSince:Long?=null
    private var trimmed=false
    fun tick(now:Long,visible:Boolean,lowMemory:Boolean):Boolean{
        if(visible){hiddenSince=null;trimmed=false;return false}
        val since=hiddenSince?:now.also{hiddenSince=it}
        if(trimmed||(!lowMemory&&now-since<10000L))return false
        trimmed=true
        return true
    }
}
