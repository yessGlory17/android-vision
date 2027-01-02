package dev.kurucan.vision

/** Shell text sizes in panel-local meters, not app font sizes or optical acuity. */
object SpatialTypography {
    const val MENU_TITLE=.046f
    const val MENU_BODY=.040f
    const val MENU_CAPTION=.029f
    const val APP_NAME=.035f
    const val APP_STATE=.026f
    const val WINDOW_TITLE=.037f
    const val CENTER_BODY=.035f
    const val TEXT_PX=56f
    const val TEXT_PADDING=16
    /** Reserve bitmap padding and ceil rounding as well as measured glyph width. */
    fun maxEm(width:Float,em:Float):Float {
        if(!width.isFinite() || !em.isFinite() || em<=0f) return .25f
        return (width/em-(TEXT_PADDING+1)/TEXT_PX).coerceAtLeast(.25f)
    }
}
