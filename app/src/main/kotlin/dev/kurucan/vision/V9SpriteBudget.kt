package dev.kurucan.vision
/** Preserve authored assets; reduce only decoded extended atlas resolution under pressure. */
object V9SpriteBudget {
    fun sample(heat:Int,lowMemory:Boolean)=if(heat>=2||lowMemory)2 else 1
    fun pageKey(id:String,page:Int,sample:Int)="$id/$page/$sample"
}
