package dev.kurucan.vision

/** Choose a stable toolbar at window rebuild, never per pointer movement or head pose. */
object AdaptiveChrome {
    const val COMPACT_W=.48f
    const val COMPACT_STEP=.135f
    fun compact(contentWidth:Float)=contentWidth<WindowChrome.TOOLBAR_W
    fun toolbarWidth(contentWidth:Float)=if(compact(contentWidth)) COMPACT_W else WindowChrome.TOOLBAR_W
    fun compactX(index:Int):Float {
        require(index in 0..2)
        return (index-1)*COMPACT_STEP
    }
    /** Conservative centered footprint including external resize handle and margins. */
    fun footprintWidth(contentWidth:Float)=maxOf(
        contentWidth+.37f,WindowChrome.titleWidth(contentWidth),toolbarWidth(contentWidth))
}
