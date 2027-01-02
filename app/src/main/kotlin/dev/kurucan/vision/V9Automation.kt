package dev.kurucan.vision

/** Explicit workspace macros, with no automatic app closure or media playback. */
object V9Automation {
    enum class Mode(val slot:Int,val preset:SpatialPresets.Kind,val profile:V9ActivityProfile){
        WORK(0,SpatialPresets.Kind.CODE,V9ActivityProfile.QUIET),
        PERSONAL(1,SpatialPresets.Kind.PRODUCTION,V9ActivityProfile.NATURAL),
        CREATE(2,SpatialPresets.Kind.PRODUCTION,V9ActivityProfile.NATURAL)
    }
    fun resolve(id:String):Mode?=Mode.entries.firstOrNull{it.name==id}
}
