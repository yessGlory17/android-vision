package dev.kurucan.vision

/** Selection follows the visible page; empty lists have no executable row. */
object MenuNavigation {
    fun move(index:Int,count:Int,delta:Int):Int =
        if(count<=0) -1 else (if(index<0) if(delta<0) count-1 else 0 else index+delta).coerceIn(0,count-1)
    fun page(index:Int)=index.coerceAtLeast(0)/SpatialStyle.MENU_PAGE
    fun first(count:Int,page:Int)=SpatialStyle.range(count,page).firstOrNull() ?: -1
}
