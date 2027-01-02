package dev.kurucan.vision

/** Visibility only. Does not modify app lifecycle, display dimensions or panel placement. */
object FocusPolicy {
    fun visible(minimized:Boolean,home:Boolean,scanning:Boolean,slot:Int,cinemaSlot:Int,focusMode:Boolean,focusedSlot:Int):Boolean =
        !minimized && !home && !scanning &&
        (cinemaSlot==0 || slot==cinemaSlot) &&
        (cinemaSlot!=0 || !focusMode || focusedSlot==0 || slot==focusedSlot)

    fun dim(cinema:Boolean,focus:Boolean,virtual:Boolean,home:Boolean,scanning:Boolean):Float =
        if(cinema) 1f else if(focus && virtual && !home && !scanning) .38f else 0f

    fun keepFocus(enabled:Boolean,visibleCount:Int)=enabled && visibleCount>0
}
