package dev.kurucan.vision

import kotlin.math.cos
import kotlin.math.sin

/** Session world anchor. Head translation and yaw do not reposition it. */
class MascotWorld {
    companion object {
        const val HEIGHT=1.55f
        const val EYE_HEIGHT=1.60f
        const val SIDE=1.65f
        const val DEPTH=3.15f
        const val WALK_MS=3400L
    }
    var initialized=false; private set
    var floor=0f; private set
    private var ox=0f; private var oz=0f; private var yaw=0f
    private var start=SIDE; private var end=SIDE
    var x=SIDE; private set
    fun anchor(eye:FloatArray,heading:Float,left:Boolean) {
        ox=eye[0];oz=eye[2];floor=eye[1]-EYE_HEIGHT;yaw=heading
        x=if(left) -SIDE else SIDE;start=x;end=x;initialized=true
    }
    fun beginWalk(left:Boolean) { start=x;end=if(left) -SIDE else SIDE }
    val walkingLeft get()=end<start
    fun walk(elapsed:Long) {
        val t=(elapsed.toFloat()/WALK_MS).coerceIn(0f,1f)
        x=start+(end-start)*t
    }
    fun setSide(left:Boolean) { x=if(left) -SIDE else SIDE;start=x;end=x }
    fun position(out:FloatArray,height:Float=HEIGHT) = positionAt(x,out,height)
    fun positionAt(localX:Float,out:FloatArray,height:Float=HEIGHT) {
        val a=Math.toRadians(yaw.toDouble())
        val c=cos(a).toFloat();val s=sin(a).toFloat()
        out[0]=ox+localX*c-DEPTH*s
        out[1]=floor+height*(.5f-8f/576f)
        out[2]=oz-localX*s-DEPTH*c
    }
}
