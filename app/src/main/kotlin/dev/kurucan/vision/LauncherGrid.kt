package dev.kurucan.vision

/** Fixed card geometry. Only the current page is interactive and rendered. */
object LauncherGrid {
    const val COLUMNS=4
    const val ROWS=3
    const val CAPACITY=COLUMNS*ROWS
    const val WIDTH=.38f
    const val HEIGHT=.25f
    const val X_STEP=.41f
    const val Y_STEP=.285f
    fun slot(index:Int):Pair<Float,Float> {
        require(index in 0 until CAPACITY)
        return ((index%COLUMNS-1.5f)*X_STEP) to (.24f-index/COLUMNS*Y_STEP)
    }
    fun nextPage(current:Int,target:Int,count:Int):Int =
        if(count<=1) 0 else ((target%count)+count)%count
    fun status(pinned:Boolean,editing:Boolean,running:Boolean,minimized:Boolean,active:Boolean):String=when {
        editing -> if(pinned) "★ Fixado" else "☆ Fixar"
        running && minimized -> "Minimizado"
        running && active -> "Ativo"
        running -> "Aberto"
        pinned -> "★ Favorito"
        else -> ""
    }
}
