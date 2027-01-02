package dev.kurucan.vision

/** Stable side-by-side follow targets in session-local floor coordinates. */
object V9CompanionFollow {
    enum class Side(val title:String,val sign:Int){
        AUTO("Automático",0), LEFT("Esquerda",-1), RIGHT("Direita",1);
        companion object {fun from(value:Int)=values()[value.coerceIn(0,2)]}
    }
    fun preferredSide(setting:Side,remembered:Int)=if(setting==Side.AUTO)remembered else setting.sign
    enum class Distance(val title:String,val offset:Float,val minimum:Float,val maximum:Float){
        CLOSE("Perto",.95f,.70f,2.1f), NORMAL("Normal",1.35f,.95f,2.8f), FAR("Afastada",2.05f,1.35f,3.5f);
        companion object {fun from(value:Int)=values()[value.coerceIn(0,2)]}
    }
    fun needsMove(actor:V9Navigation.Point,viewer:V9Navigation.Point,previous:V9Navigation.Point?,spacing:Distance=Distance.NORMAL):Boolean {
        val distance=V9Navigation.distance(actor,viewer)
        return previous==null||V9Navigation.distance(viewer,previous)>.65f||distance>spacing.maximum||distance<spacing.minimum
    }
    fun side(viewer:V9Navigation.Point,forward:V9Navigation.Point,point:V9Navigation.Point):Int {
        val cross=(forward.x-viewer.x)*(point.z-viewer.z)-(forward.z-viewer.z)*(point.x-viewer.x)
        return if(cross>.05f)1 else if(cross<-.05f)-1 else 0
    }
    fun target(actor:V9Navigation.Point,viewer:V9Navigation.Point,forward:V9Navigation.Point,obstacles:List<V9Navigation.Obstacle>,preferredSide:Int=0,spacing:Distance=Distance.NORMAL):V9Navigation.Point? {
        val fx=forward.x-viewer.x;val fz=forward.z-viewer.z
        val len=kotlin.math.hypot(fx,fz)
        if(len<.01f||!len.isFinite())return null
        val x=fx/len;val z=fz/len
        val candidates=listOf(1f,-1f).flatMap{side->listOf(spacing.offset,spacing.offset+.4f).map{offset->
            V9Navigation.bounded(V9Navigation.Point(viewer.x+x*.85f-z*side*offset,viewer.z+z*.85f+x*side*offset))
        }}
        return candidates.distinct().filter{V9Navigation.distance(it,viewer)>=spacing.minimum+.2f&&V9Navigation.distance(it,viewer)<=spacing.maximum-.2f}
            .sortedWith(compareBy<V9Navigation.Point>{if(preferredSide==0||side(viewer,forward,it)==preferredSide)0 else 1}.thenBy{V9Navigation.distance(actor,it)})
            .firstOrNull{V9Navigation.route(actor,it,obstacles)!=null}
    }
}
