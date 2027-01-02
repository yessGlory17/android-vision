package dev.kurucan.vision

/** Session-only operational history. Never records search terms or conversation text. */
class V9CommandHistory {
    data class Entry(val title:String,val at:Long)
    private val entries=ArrayDeque<Entry>()
    fun record(raw:String,now:Long){
        val sequence=V9VoiceSequence.parse(raw)
        val kind=VoiceCommand.parse(raw).kind
        val action=V9VoiceCommand.parse(raw)
        val title=when{
            sequence!=null->"Sequência de aplicativos (${sequence.size} ações)"
            action!=null->"Personagem · "+action.name
            kind==VoiceCommand.Kind.WEB_SEARCH->"Pesquisa no navegador"
            kind!=VoiceCommand.Kind.UNKNOWN->"Sistema · "+kind.name
            else->return
        }
        entries.addFirst(Entry(title,now))
        while(entries.size>20)entries.removeLast()
    }
    fun snapshot():List<Entry> = entries.toList()
    fun clear(){entries.clear()}
}
