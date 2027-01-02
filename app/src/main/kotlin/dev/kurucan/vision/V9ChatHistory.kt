package dev.kurucan.vision

/** Volatile UI transcript; deliberately separate from opt-in persistent memory. */
class V9ChatHistory {
    data class Turn(val question:String,val answer:String)
    private val turns=mutableListOf<Turn>()
    val size get()=turns.size
    fun add(question:String,answer:String){
        if(question.isBlank()||answer.isBlank())return
        val turn=Turn(question.take(240),answer.take(2400))
        if(turns.lastOrNull()==turn)return
        turns.add(turn)
        if(turns.size>20)turns.removeAt(0)
    }
    fun get(index:Int):Turn?=turns.getOrNull(index)
    fun clear(){turns.clear()}
}
