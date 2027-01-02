package dev.kurucan.vision

/** Dance playlist selection, independent of media detection. */
object V9DanceSequence {
    fun select(available:List<String>,favorites:Set<String>?=null):List<String> =
        available.distinct().filter{favorites==null||it in favorites}
}
