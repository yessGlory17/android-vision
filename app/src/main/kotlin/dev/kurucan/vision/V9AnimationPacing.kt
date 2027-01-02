package dev.kurucan.vision

/** Time-scale authored gestures without changing their frame order or floor position. */
object V9AnimationPacing {
    fun scale(clip:V9Clip):Float=when {
        clip.category=="Danças HD"->1f
        clip.id in listOf("walk","walk_back","sit_floor")->1f
        clip.id in listOf("sleep","sit","sit_alt","sit_alt2","stretch")->.85f
        clip.id in listOf("heart","hug","kiss","wave","greeting","shy","confident","success")->.80f
        else->1f
    }
    fun advance(elapsed:Float,dt:Float,clip:V9Clip):Float=elapsed+dt.coerceIn(0f,100f)*scale(clip)
}
