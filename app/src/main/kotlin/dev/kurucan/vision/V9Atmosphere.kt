package dev.kurucan.vision

/** Lightweight beach color grading, without regenerating the panorama. */
enum class V9Atmosphere(val title:String,val red:Float,val green:Float,val blue:Float,val shade:Float){
    DAY("Dia",1f,1f,1f,1f),
    SUNSET("Entardecer",1.12f,.86f,.68f,.87f),
    NIGHT("Noite",.48f,.66f,1f,.62f);
    // Zenith and horizon tints; zero blend keeps the original daylight panorama.
    val skyBlend get()=when(this){DAY->0f;SUNSET->.55f;NIGHT->.94f}
    val skyWarmth get()=if(this==SUNSET)1f else 0f
    companion object {fun from(value:Int)=values()[value.coerceIn(0,values().lastIndex)]}
}
