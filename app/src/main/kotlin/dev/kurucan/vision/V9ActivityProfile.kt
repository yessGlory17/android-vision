package dev.kurucan.vision

/** User-selected companion autonomy, independent of manual actions and thermal limits. */
enum class V9ActivityProfile(val title:String,val routineScale:Float,val spontaneousVoice:Boolean,val social:Boolean){
    QUIET("Discreta",.45f,false,false),
    NATURAL("Natural",1f,true,true),
    ACTIVE("Animada",1.45f,true,true);
    companion object {fun from(value:Int)=values()[value.coerceIn(0,values().lastIndex)]}
}
