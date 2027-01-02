package dev.kurucan.vision

/** Head direction is an attention proxy, not eye tracking. One reaction per encounter. */
class V9Social {
    enum class Event { ATTENTION, NEAR }
    private var dwell=0f
    private var cooldown=0f
    private var attentionUsed=false
    private var near=false
    fun tick(dtMs:Float,distance:Float,alignment:Float,eligible:Boolean):Event?{
        if(!dtMs.isFinite()||!distance.isFinite()||!alignment.isFinite())return null
        val dt=dtMs.coerceIn(0f,100f)
        cooldown=(cooldown-dt).coerceAtLeast(0f)
        if(distance>2.4f)near=false
        if(alignment<.94f){attentionUsed=false;dwell=0f}
        if(!eligible){dwell=0f;return null}
        if(alignment<.98f||distance>4f){dwell=0f;return null}
        if(!near&&distance<=1.9f&&cooldown==0f){
            near=true;attentionUsed=true;cooldown=25000f;dwell=0f;return Event.NEAR
        }
        dwell+=dt
        if(!attentionUsed&&dwell>=1800f&&cooldown==0f){
            attentionUsed=true;cooldown=25000f;dwell=0f;return Event.ATTENTION
        }
        return null
    }
}
