package dev.kurucan.vision

/** Foreground, bounded follow-up listening; no continuous microphone. */
class V9ConversationSession {
    private var until=0L
    private var remaining=0
    fun start(now:Long){until=now+120000L;remaining=5}
    fun active(now:Long)=remaining>0&&now<until
    fun next(now:Long):Boolean{if(!active(now))return false;remaining--;return true}
    fun stop(){until=0;remaining=0}
}
