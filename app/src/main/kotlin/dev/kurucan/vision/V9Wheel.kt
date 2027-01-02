package dev.kurucan.vision

/** One ordered action catalog drives both rendering and selection. */
object V9Wheel {
    data class Slot(val x:Float,val y:Float)
    fun slots(count:Int):List<Slot>{
        require(count in 1..8)
        return (0 until count).map{i->
            val a=Math.PI/2-i*2*Math.PI/count
            Slot((.59*kotlin.math.cos(a)).toFloat(),(.47*kotlin.math.sin(a)).toFloat())
        }
    }
}
