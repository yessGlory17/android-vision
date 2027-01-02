package dev.kurucan.vision

/** Fictional energy-driven rest cycle, with hysteresis and a minimum rest interval. */
class V9RestPolicy {
    private var resting=false
    private var since=0L
    fun update(now:Long,energy:Float,eligible:Boolean):Boolean {
        if(!eligible||!energy.isFinite()){resting=false;return false}
        if(!resting&&energy<30f){resting=true;since=now}
        if(resting&&energy>=55f&&now-since>=15000L)resting=false
        return resting
    }
    fun cancel(){resting=false}
}
