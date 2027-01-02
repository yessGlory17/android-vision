package dev.kurucan.vision

/** Explicit events from recognizer, assistant request and TTS, not inferred audio. */
object V9Conversation {
    enum class State { IDLE, LISTENING, THINKING, SPEAKING }
    fun gesture(expression:String):List<String> = when(expression){
        "happy"->listOf("success","heart","wave")
        "curious","concerned"->listOf("think")
        "shy"->listOf("shy")
        "greeting"->listOf("wave","rc28_aceno")
        else->emptyList()
    }
    /** One short opening gesture, then return to the authored talking loop. */
    fun opening(expression:String?,available:Set<String>):String? =
        gesture(expression.orEmpty()).firstOrNull{it in available&&it!="think"}
    fun speakingClip(expression:String?,elapsed:Float,available:Set<String>):String =
        if(elapsed<1200f)opening(expression,available)?:"talk" else "talk"
    fun clip(state:State):String?=when(state){
        State.IDLE->null
        State.LISTENING->"think"
        State.THINKING->"think"
        State.SPEAKING->"talk"
    }
}
