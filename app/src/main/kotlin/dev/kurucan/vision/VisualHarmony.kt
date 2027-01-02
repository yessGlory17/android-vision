package dev.kurucan.vision

/** Virtual-world grading only; the real camera and app textures are not graded. */
object VisualHarmony {
    const val BEACH_SATURATION=.86f
    const val BEACH_HIGHLIGHT=.12f
    const val CINEMA_SATURATION=.96f
    const val CINEMA_HIGHLIGHT=.04f
    data class Grade(val saturation:Float,val highlight:Float)
    fun grade(world:Int)=when(world) {
        WorldCatalog.BEACH -> Grade(BEACH_SATURATION,BEACH_HIGHLIGHT)
        WorldCatalog.CINEMA -> Grade(CINEMA_SATURATION,CINEMA_HIGHLIGHT)
        else -> Grade(1f,0f)
    }
    const val SHADOW_ALPHA=.30f
    const val SHADOW_PAD=.11f
}
