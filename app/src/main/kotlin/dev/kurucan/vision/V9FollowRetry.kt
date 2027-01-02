package dev.kurucan.vision

/** Limit expensive route searches when the companion cannot find a free path. */
class V9FollowRetry {
    private var next=0L
    private var failures=0
    fun ready(now:Long)=now>=next
    fun result(now:Long,found:Boolean){
        if(found){reset();return}
        failures=(failures+1).coerceAtMost(4)
        next=now+minOf(8000L,1000L shl failures)
    }
    fun reset(){next=0L;failures=0}
}
