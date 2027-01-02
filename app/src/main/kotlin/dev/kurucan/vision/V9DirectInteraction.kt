package dev.kurucan.vision

/** Disambiguates a single mouse tap from a double tap without swallowing drags. */
class V9DirectInteraction {
    enum class Action { NONE, MENU, AFFECTION }
    private var pendingAt:Long?=null
    private var x=0f
    private var y=0f
    private var nextAffection=0
    fun tap(now:Long,u:Float,v:Float):Action{
        val previous=pendingAt
        if(previous!=null&&now-previous in 0L..280L&&kotlin.math.hypot(u-x,v-y)<=.24f){
            cancel();return Action.AFFECTION
        }
        pendingAt=now;x=u;y=v
        return Action.NONE
    }
    fun tick(now:Long,eligible:Boolean,held:Boolean=false):Action{
        if(!eligible){cancel();return Action.NONE}
        if(held)return Action.NONE
        val start=pendingAt?:return Action.NONE
        if(now-start<280L)return Action.NONE
        cancel();return Action.MENU
    }
    fun cancel(){pendingAt=null}
    enum class Zone { FACE, HAND_AREA, BODY, OTHER }
    /** Conservative normalized regions, used only for the idle sprite after alpha hit testing. */
    fun zone(u:Float,v:Float,mirrored:Boolean=false):Zone{
        if(!u.isFinite()||!v.isFinite())return Zone.OTHER
        val x=if(mirrored)-u else u
        return when{
            kotlin.math.abs(x)<.20f&&v in .23f.. .43f->Zone.FACE
            kotlin.math.abs(x) in .17f.. .40f&&v in -.16f.. .10f->Zone.HAND_AREA
            kotlin.math.abs(x)<.22f&&v in -.12f.. .22f->Zone.BODY
            else->Zone.OTHER
        }
    }
    fun reaction(zone:Zone,available:Set<String>):String?=when(zone){
        Zone.FACE->listOf("shy","think","wave").firstOrNull{it in available}
        Zone.HAND_AREA->listOf("wave","rc28_aceno").firstOrNull{it in available}
        Zone.BODY,Zone.OTHER->affection(available)
    }
    fun affection(available:Set<String>):String?{
        val ids=listOf("heart","hug","kiss","love").filter{it in available}
        if(ids.isEmpty())return null
        return ids[nextAffection++%ids.size]
    }
}
