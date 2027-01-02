package dev.kurucan.vision

/** Short clip-boundary dissolve only; never blend consecutive authored frames. */
class V9Transition{
    var previous=0;private set
    var mirrored=false;private set
    private var elapsed=0f
    private var duration=0f
    val active get()=previous!=0&&elapsed<duration
    val mix get():Float{
        if(!active)return 1f
        val x=(elapsed/duration).coerceIn(0f,1f)
        return x*x*(3f-2f*x)
    }
    fun start(texture:Int,oldMirror:Boolean,from:String,to:String){
        clear()
        if(texture==0||from==to)return
        previous=texture;mirrored=oldMirror
        duration=if(from=="idle"||to=="idle")100f else 75f
    }
    fun tick(dtMs:Float){
        if(dtMs.isFinite())elapsed+=dtMs.coerceIn(0f,100f)
        if(elapsed>=duration)clear()
    }
    fun clear(){previous=0;elapsed=0f;duration=0f;mirrored=false}
}
