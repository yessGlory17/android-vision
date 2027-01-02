package dev.kurucan.vision

/** Optional environmental rain; expensive animated effects are disabled under thermal pressure. */
object V9Rain {
    fun intensity(setting:Int,heat:Int,lowMemory:Boolean):Float =
        if(heat>=2||lowMemory)0f else if(heat==1)setting.coerceIn(0,2)*.25f else setting.coerceIn(0,2)*.5f
}
