package dev.kurucan.vision

/** Reports requests, not successful Android activity starts. */
object V9LaunchFeedback {
    fun fits(existing:Int,newCount:Int,limit:Int)=newCount>=0&&existing+newCount<=limit
    fun summary(restored:Int,requested:Int):String {
        val parts=mutableListOf<String>()
        if(restored>0)parts.add("$restored "+if(restored==1)"janela recuperada" else "janelas recuperadas")
        if(requested>0)parts.add("$requested "+if(requested==1)"abertura solicitada" else "aberturas solicitadas")
        return if(parts.isEmpty())"Nenhuma abertura solicitada." else parts.joinToString(". ")+"."
    }
}
