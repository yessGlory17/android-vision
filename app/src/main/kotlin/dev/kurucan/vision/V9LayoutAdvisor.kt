package dev.kurucan.vision

/** Suggest geometry using only installed app identifiers and visible window counts. */
object V9LayoutAdvisor {
    data class Suggestion(val kind:SpatialPresets.Kind,val reason:String)
    fun suggest(activePackage:String?,visibleCount:Int):Suggestion?{
        if(visibleCount<=0)return null
        val pkg=activePackage.orEmpty().lowercase(java.util.Locale.ROOT)
        return when{
            pkg in setOf("com.netflix.mediaclient","com.google.android.youtube","com.amazon.avod.thirdpartyclient","com.disney.disneyplus","com.mxtech.videoplayer.ad","org.videolan.vlc")->Suggestion(SpatialPresets.Kind.MEDIA,"Aplicativo de vídeo em foco")
            visibleCount==1->Suggestion(SpatialPresets.Kind.READING,"Uma janela visível")
            pkg in setOf("com.termux","com.aor.droidedit","com.foxdebug.acodefree","com.foxdebug.acode")->Suggestion(SpatialPresets.Kind.CODE,"Editor ou terminal em foco")
            else->Suggestion(SpatialPresets.Kind.PRODUCTION,"Múltiplas janelas visíveis")
        }
    }
}
