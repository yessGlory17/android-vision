package dev.kurucan.vision

/** Keep playback expressive without changing the configured voice identity. */
object V9VoiceDelivery {
    fun rate(base:Int,expression:String,enabled:Boolean):Int{
        val offset=if(enabled)when(expression){"happy","greeting"->5;"shy"->-4;"concerned"->-6;"curious"->-2;else->0}else 0
        return (base.coerceIn(75,125)+offset).coerceIn(75,125)
    }
}
