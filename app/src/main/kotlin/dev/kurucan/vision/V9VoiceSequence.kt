package dev.kurucan.vision

/** A deliberately narrow sequence grammar. Validate every clause before doing anything. */
object V9VoiceSequence {
    fun parse(raw:String):List<String>?{
        if(raw.length>240)return null
        val normalized=VoiceCommand.normalize(raw)
        if(Regex("\\b(nao|nunca|sem|exceto|se|como|porque|quando)\\b").containsMatchIn(normalized))return null
        val clauses=raw.lowercase(java.util.Locale.ROOT).replace(Regex("^\\s*minerva[, ]+"),"")
            .split(Regex("\\s*,\\s*|\\s+e depois\\s+|\\s+depois\\s+|\\s+e\\s+"))
            .map{it.trim()}.filter{it.isNotEmpty()}
        if(clauses.size !in 2..4)return null
        if(clauses.any{V9AgentTools.single(it)==null})return null
        // Only opening apps and arranging windows are supported in the first release.
        val kinds=clauses.map{VoiceCommand.parse(it).kind}
        if(kinds.any{it!=VoiceCommand.Kind.OPEN&&it!=VoiceCommand.Kind.GATHER})return null
        if(kinds.count{it==VoiceCommand.Kind.GATHER}>1||kinds.dropLast(1).contains(VoiceCommand.Kind.GATHER))return null
        return clauses
    }
}
