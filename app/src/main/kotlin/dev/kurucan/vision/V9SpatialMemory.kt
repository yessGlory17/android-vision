package dev.kurucan.vision

/** Positions are relative to the session anchor, scoped to the selected virtual environment. */
object V9SpatialMemory {
    const val SLOTS=3
    data class Saved(val point:V9Navigation.Point,val rest:Boolean)
    fun encode(saved:Saved):String? {
        val p=saved.point
        if(!p.x.isFinite()||!p.z.isFinite()||p.x !in -6f..6f||p.z !in -6f..6f)return null
        return "${p.x},${p.z},${if(saved.rest)1 else 0}"
    }
    fun decode(raw:String?):Saved? {
        val parts=raw?.split(",")?:return null
        if(parts.size!=3||parts[2] !in listOf("0","1"))return null
        val x=parts[0].toFloatOrNull()?:return null
        val z=parts[1].toFloatOrNull()?:return null
        val saved=Saved(V9Navigation.Point(x,z),parts[2]=="1")
        return if(encode(saved)!=null)saved else null
    }
    fun key(world:Int,slot:Int):String {
        require(world>=0&&slot in 0 until SLOTS)
        return "mascot_position_v1_${world}_${slot}"
    }
}
