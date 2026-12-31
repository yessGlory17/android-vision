package dev.kurucan.vision

/** Explicit local queries; no launching apps while the device may be locked. */
object WearableCommand {
    enum class Kind { TIME, DATE, BATTERY, VOLUME, HELP, STOP, UNKNOWN }
    fun parse(raw: String): Kind {
        val text = VoiceCommand.normalize(raw).removePrefix("link ").removePrefix("cosmodex ").removeSuffix(" por favor").trim()
        return when (text) {
            "que horas sao", "horas", "qual a hora", "me diga as horas" -> Kind.TIME
            "qual a data", "que dia e hoje", "data de hoje" -> Kind.DATE
            "bateria", "quanto de bateria", "quanto tenho de bateria", "nivel da bateria" -> Kind.BATTERY
            "volume", "qual o volume" -> Kind.VOLUME
            "ajuda", "comandos", "o que voce sabe fazer" -> Kind.HELP
            "parar", "cancelar", "encerrar" -> Kind.STOP
            else -> Kind.UNKNOWN
        }
    }
}
