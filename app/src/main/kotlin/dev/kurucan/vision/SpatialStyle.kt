package dev.kurucan.vision

/** Lightweight spatial shell palette. Fresh arrays because elements animate their own colors. */
object SpatialStyle {
    fun surface()=floatArrayOf(.055f,.070f,.088f,.985f)
    fun inset()=floatArrayOf(.038f,.050f,.066f,.98f)
    fun separator()=floatArrayOf(.22f,.29f,.35f,.55f)
    fun chromeVisible(active:Boolean,held:Boolean)=active || held
    fun control()=floatArrayOf(.095f,.122f,.150f,.97f)
    fun selected()=floatArrayOf(.115f,.285f,.37f,1f)
    fun accent()=floatArrayOf(.35f,.76f,.96f,1f)
    fun muted()=floatArrayOf(.43f,.53f,.62f,.9f)
    /** Uniform color feedback: no pointer-relative hotspot or geometry change. */
    fun feedback(hover:Float,press:Float)=
        (.12f*hover.coerceIn(0f,1f)-.18f*press.coerceIn(0f,1f))
    fun shade(channel:Float,feedback:Float):Float =
        (if(feedback>=0f) channel+(1f-channel)*feedback else channel*(1f+feedback)).coerceIn(0f,1f)
    const val DOCK_STEP=.185f
    const val DOCK_TILE_W=.174f
    const val DOCK_TILE_H=.226f
    const val CENTER_W=1.32f
    const val CENTER_H=1.02f
    const val CENTER_COL=.30f
    const val CENTER_TILE_W=.56f
    const val CENTER_TILE_H=.105f
    fun centerRow(index:Int)=.18f-index*.12f
    const val MENU_PAGE=5
    fun pages(count:Int)=((count.coerceAtLeast(1)+MENU_PAGE-1)/MENU_PAGE)
    fun range(count:Int,page:Int):IntRange {
        val start=page.coerceIn(0,pages(count)-1)*MENU_PAGE
        return start until minOf(count,start+MENU_PAGE)
    }
}
