package dev.kurucan.vision

/** Resolve only apps actually present in the launcher; never launch a guessed package. */
object V9AppVoice {
    private val aliases=mapOf("spotifai" to "spotify","spot fai" to "spotify","net flix" to "netflix","chat g p t" to "chatgpt","google mapas" to "maps","google maps" to "maps","mapas" to "maps","g mail" to "gmail")
    fun name(raw:String):String{
        val n=VoiceCommand.normalize(raw)
        return aliases[n]?:VoiceCommand.appName(n)
    }
    fun matches(query:String,labels:List<String>):List<Int>{
        val n=name(query)
        if(n.isBlank())return emptyList()
        val exact=labels.indices.filter{name(labels[it])==n}
        return if(exact.isNotEmpty())exact else labels.indices.filter{name(labels[it]).startsWith("$n ")}
    }
}
