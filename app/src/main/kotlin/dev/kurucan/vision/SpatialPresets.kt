package dev.kurucan.vision

/** Presets change shell geometry only; no app launch, display resize or preference writes. */
object SpatialPresets {
    enum class Kind(val title:String,val bend:Int,val distance:Float,val scale:Float,val isolated:Boolean,val cinema:Boolean) {
        CODE("Programação",0,2.6f,1.05f,false,false),
        PRODUCTION("Produção ChatGPT",30,2.5f,1.05f,false,false),
        READING("Leitura",0,2.0f,1f,true,false),
        MEDIA("Entretenimento",0,4.5f,1f,false,true)
    }
    fun preferredSlot(slots:List<Int>,active:Int?):Int? =
        active?.takeIf { it in slots } ?: slots.sorted().getOrNull(slots.size/2)
    fun sameMembers(before:Map<Int,Boolean>,after:Map<Int,Boolean>)=before==after
}
