package dev.kurucan.vision

/** Bounded foreground experiment, not an always-on hotword service. */
object WakePhrase {
    const val SESSION_MS = 60_000L
    const val MAX_ATTEMPTS = 4
    fun sessionMs(extended:Boolean)=if(extended)180_000L else SESSION_MS
    fun maxAttempts(extended:Boolean)=if(extended)12 else MAX_ATTEMPTS
    private val names=listOf("ei minerva","oi minerva","hey minerva","minerva","ei link","hey link")
    fun stops(raw:String):Boolean=VoiceCommand.normalize(raw) in names.flatMap{listOf("$it pare de ouvir","$it encerre a escuta")}
    fun matches(raw:String):Boolean=VoiceCommand.normalize(raw) in names
    fun command(raw:String):String?{
        val text=VoiceCommand.normalize(raw)
        if(text.length>240)return null
        val prefix=names.firstOrNull{text.startsWith("$it ")}?:return null
        val tail=raw.trim().replaceFirst(Regex("^"+prefix.replace(" ","[ ,]+")+"[ ,]+",RegexOption.IGNORE_CASE),"").trim()
        return if(V9VoiceSequence.parse(tail)!=null)tail else V9AgentTools.single(VoiceCommand.normalize(tail))
    }
}
