package dev.kurucan.vision

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Keep the companion out of the viewer-to-monitor corridor, not just the monitor's physical rectangle. */
object V9SpatialAwareness {
    fun occludes(point:V9Navigation.Point,viewer:V9Navigation.Point,monitor:V9Navigation.Obstacle):Boolean{
        val dx=monitor.point.x-viewer.x;val dz=monitor.point.z-viewer.z
        val length=V9Navigation.distance(viewer,monitor.point)
        if(length<.5f)return false
        val px=point.x-viewer.x;val pz=point.z-viewer.z
        val along=(px*dx+pz*dz)/length
        val side=abs(px*dz-pz*dx)/length
        val width=(monitor.halfW*(along/length).coerceIn(0f,1f)+.38f)
        return along in .45f..(length+.15f)&&side<width
    }
    fun safe(point:V9Navigation.Point,viewer:V9Navigation.Point,monitors:List<V9Navigation.Obstacle>):Boolean=
        V9Navigation.distance(point,viewer)>=.95f&&monitors.none{occludes(point,viewer,it)}
    fun sideSpot(from:V9Navigation.Point,viewer:V9Navigation.Point,monitors:List<V9Navigation.Obstacle>,obstacles:List<V9Navigation.Obstacle>):V9Navigation.Point?{
        val candidates=mutableListOf<V9Navigation.Point>()
        for(r in listOf(1.5f,2.1f,2.8f))for(i in 0..15){
            val a=i*Math.PI/8
            candidates.add(V9Navigation.bounded(V9Navigation.Point(viewer.x+r*cos(a).toFloat(),viewer.z+r*sin(a).toFloat())))
        }
        return candidates.distinct().filter{safe(it,viewer,monitors)&&V9Navigation.distance(from,it)>.25f}
            .sortedBy{V9Navigation.distance(from,it)}
            .firstOrNull{V9Navigation.route(from,it,obstacles)!=null}
    }
}
