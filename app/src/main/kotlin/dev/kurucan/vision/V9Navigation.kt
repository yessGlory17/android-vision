package dev.kurucan.vision

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.hypot

/** Small visibility graph in session-local floor coordinates. No terrain/navmesh assumption. */
object V9Navigation {
    data class Point(val x:Float,val z:Float)
    data class Spot(val id:String,val point:Point)
    data class Obstacle(val point:Point,val yaw:Float,val halfW:Float,val halfD:Float)
    val spots=listOf(Spot("direita",Point(1.65f,-3.15f)),Spot("esquerda",Point(-1.65f,-3.15f)),
        Spot("centro",Point(0f,-2.25f)),Spot("lateral-esquerda",Point(-2.65f,-2.4f)),Spot("lateral-direita",Point(2.65f,-2.4f)))
    fun distance(a:Point,b:Point)=hypot(a.x-b.x,a.z-b.z)
    private fun inside(p:Point)=p.x in -6f..6f && p.z in -6f..6f
    fun bounded(p:Point)=Point(p.x.coerceIn(-6f,6f),p.z.coerceIn(-6f,6f))
    fun clear(a:Point,b:Point,obstacles:List<Obstacle>):Boolean {
        if(!inside(a)||!inside(b)) return false
        return obstacles.none { o ->
            val c=cos(o.yaw);val s=sin(o.yaw)
            fun local(p:Point):Point { val x=p.x-o.point.x;val z=p.z-o.point.z;return Point(x*c-z*s,x*s+z*c) }
            val u=local(a);val v=local(b)
            MascotRoutine.crosses(u.x,u.z,v.x,v.z,o.halfW,o.halfD)
        }
    }
    fun route(a:Point,b:Point,obstacles:List<Obstacle>):List<Point>? {
        if(!clear(a,a,obstacles)||!clear(b,b,obstacles))return null
        if(clear(a,b,obstacles))return listOf(b)
        val nodes=mutableListOf(a,b)
        for(x in listOf(-5.5f,-3.8f,-2.6f,-1.3f,0f,1.3f,2.6f,3.8f,5.5f))for(z in listOf(-5.6f,-3.15f,-1.6f,0f,1.6f,3.15f,5.6f)){
            val p=Point(x,z);if(p !in nodes && clear(p,p,obstacles))nodes.add(p)
        }
        val cost=FloatArray(nodes.size){Float.POSITIVE_INFINITY};val prev=IntArray(nodes.size){-1};val done=BooleanArray(nodes.size)
        cost[0]=0f
        repeat(nodes.size){
            var k=-1
            for(i in nodes.indices)if(!done[i]&&(k<0||cost[i]<cost[k]))k=i
            if(k<0||!cost[k].isFinite())return null
            if(k==1){val path=mutableListOf<Point>();while(k!=0){path.add(nodes[k]);k=prev[k]};return path.asReversed()}
            done[k]=true
            for(i in nodes.indices)if(!done[i]&&i!=k){
                val next=cost[k]+distance(nodes[k],nodes[i])
                if(next<cost[i]&&clear(nodes[k],nodes[i],obstacles)){cost[i]=next;prev[i]=k}
            }
        }
        return null
    }
    /** Select a reachable floor rest point with enough room for a seated sprite. */
    /** Find the closest reachable alternative to the requested viewer-relative position. */
    fun near(a:Point,desired:Point,viewer:Point,obstacles:List<Obstacle>):Point? {
        val candidates=mutableListOf(bounded(desired))
        for(r in listOf(.35f,.7f,1.05f))for(i in 0..7){
            val angle=i*Math.PI/4
            candidates.add(bounded(Point(desired.x+r*cos(angle).toFloat(),desired.z+r*sin(angle).toFloat())))
        }
        return candidates.distinct().filter{distance(it,viewer)>=.9f}
            .sortedBy{distance(it,desired)}.firstOrNull{route(a,it,obstacles)!=null}
    }
    fun restSpot(a:Point,obstacles:List<Obstacle>):Pair<Spot,List<Point>>? {
        return spots.filter{spot->
            listOf(-.45f,0f,.45f).all{x->listOf(-.45f,0f,.45f).all{z->
                clear(spot.point,Point(spot.point.x+x,spot.point.z+z),obstacles)}}
        }.mapNotNull{spot->route(a,spot.point,obstacles)?.let{spot to it}}
            .minByOrNull{(spot,_)->distance(a,spot.point)}
    }
    fun choose(a:Point,obstacles:List<Obstacle>,last:String?):Pair<Spot,List<Point>>? {
        val start=spots.indexOfFirst{it.id==last}
        for(i in 1..spots.size){
            val spot=spots[(start+i)%spots.size]
            if(spot.id==last||distance(a,spot.point)<=.65f)continue
            val route=route(a,spot.point,obstacles)?:continue
            return spot to route
        }
        return null
    }
}

/** Session anchor is independent of eye movement after creation. */
class V9World {
    var initialized=false;private set
    var floor=0f;private set
    var heading=0f;private set
    private var ox=0f;private var oz=0f
    fun anchor(eye:FloatArray,yaw:Float){ox=eye[0];oz=eye[2];floor=eye[1]-MascotWorld.EYE_HEIGHT;heading=yaw;initialized=true}
    private fun angle()=Math.toRadians(heading.toDouble()).toFloat()
    fun local(x:Float,z:Float):V9Navigation.Point{
        val a=angle();val dx=x-ox;val dz=z-oz
        return V9Navigation.Point(dx*cos(a)-dz*sin(a),dx*sin(a)+dz*cos(a))
    }
    fun position(p:V9Navigation.Point,out:FloatArray){
        val a=angle();out[0]=ox+p.x*cos(a)+p.z*sin(a);out[2]=oz-p.x*sin(a)+p.z*cos(a)
        out[1]=floor+V9LibraryGeometry.CENTER_Y
    }
}
object V9LibraryGeometry {
    const val CELL_W=320
    const val CELL_H=368
    const val HEIGHT=1.55f*368f/360f
    const val WIDTH=1.55f*320f/360f
    const val CENTER_Y=1.55f*(360f-184f)/360f
}
