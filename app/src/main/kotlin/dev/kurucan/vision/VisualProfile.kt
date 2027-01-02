package dev.kurucan.vision

/** Final stereo composition only: never changes the physical lens geometry. */
object VisualProfile {
    const val AUTO=0
    const val READ=1
    const val SOFT=2
    // Weight of the center sample; 1 means no multisampling.
    fun centerWeight(mode:Int, scale:Float):Float = when {
        mode==SOFT -> 0f
        scale<=1f -> 1f
        mode==READ -> .75f
        else -> 0f
    }
    fun brightness(percent:Int)=percent.coerceIn(65,100)/100f
    fun warmth(percent:Int)=percent.coerceIn(0,20)/100f
    /** Half-texel safety margin in the combined side-by-side render target. */
    fun eyeBounds(eye:Int, textureWidth:Int):Pair<Float,Float> {
        val margin=.5f/textureWidth.coerceAtLeast(2)
        val start=if(eye==0) 0f else .5f
        return (start+margin) to (start+.5f-margin)
    }
}
