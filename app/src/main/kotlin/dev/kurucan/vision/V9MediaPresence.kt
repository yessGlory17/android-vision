package dev.kurucan.vision

/** Debounce Android media activity; assistant speech is not a dance trigger. */
class V9MediaPresence {
    var active=false;private set
    private var samples=0
    private var suppressUntil=0L
    fun sample(now:Long,detected:Boolean,dialogue:Boolean):Boolean {
        if(dialogue){suppressUntil=now+1800L;active=false;samples=0;return false}
        if(now<suppressUntil){active=false;samples=0;return false}
        samples=if(detected)(samples+1).coerceAtMost(3) else (samples-1).coerceAtLeast(0)
        if(samples>=2)active=true
        if(samples==0)active=false
        return active
    }
}
