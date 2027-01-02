package dev.kurucan.vision

/** Low resolution alpha hit map in top-left image coordinates. */
class V9HitMask(private val width:Int,private val height:Int,private val pixels:BooleanArray){
    fun contains(u:Float,v:Float,mirrored:Boolean=false):Boolean{
        if(!u.isFinite()||!v.isFinite()||u !in 0f..1f||v !in 0f..1f)return false
        val x=((if(mirrored)1f-u else u)*width).toInt().coerceIn(0,width-1)
        val y=(v*height).toInt().coerceIn(0,height-1)
        return pixels[y*width+x]
    }
}
