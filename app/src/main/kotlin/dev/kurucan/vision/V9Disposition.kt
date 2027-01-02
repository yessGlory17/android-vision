package dev.kurucan.vision

/** Fictional character state; never infers the user's emotional or physical condition. */
class V9Disposition {
    enum class Mood { PLAYFUL, CALM, RESTING }
    var energy=85f;private set
    var mood=Mood.CALM;private set
    private var enthusiasm=0f
    fun reset(){energy=85f;mood=Mood.CALM;enthusiasm=0f}
    fun tick(dtMs:Float,active:Boolean,resting:Boolean,music:Boolean){
        if(!dtMs.isFinite())return
        val seconds=dtMs.coerceIn(0f,100f)/1000f
        energy=(energy+seconds*(if(resting)1.1f else if(active)-.65f else .12f)).coerceIn(0f,100f)
        enthusiasm=(enthusiasm+seconds*(if(music) .12f else -.04f)).coerceIn(0f,1f)
        mood=when {
            energy<30f||(mood==Mood.RESTING&&energy<55f)->Mood.RESTING
            enthusiasm>.55f&&energy>55f->Mood.PLAYFUL
            else->Mood.CALM
        }
    }
    fun greet(){enthusiasm=(enthusiasm+.3f).coerceAtMost(1f)}
    fun respond(expression:String){enthusiasm=(enthusiasm+when(expression){"happy","greeting"->.22f;"concerned"->-.12f;else->0f}).coerceIn(0f,1f)}
    fun weight(id:String):Int=when(mood){
        Mood.RESTING->when(id){"walk","wave","rc28_aceno"->1;"sit_floor","sleep"->5;else->2}
        Mood.PLAYFUL->when(id){"wave","rc28_aceno","stretch","confident"->4;"sleep"->1;else->2}
        Mood.CALM->2
    }
}
