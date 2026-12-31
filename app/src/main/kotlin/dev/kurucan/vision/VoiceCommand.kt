package dev.kurucan.vision

import java.text.Normalizer
import java.util.Locale

/** Offline, deterministic intent engine. No arbitrary execution or cloud requests. */
data class VoiceCommand(val kind: Kind, val argument: String = "") {
    enum class Kind { OPEN, HOME, SETTINGS, ENVIRONMENTS, GATHER, RECENTER, BACK, CINEMA, CINEMA_ON, CINEMA_OFF, VOLUME_UP, VOLUME_DOWN, NEXT, PREVIOUS, BIGGER, SMALLER, NEARER, FARTHER, ENVIRONMENT, HELP, UNKNOWN }
    companion object {
        fun normalize(value: String): String =
            Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
                .replace(Regex("\\s+"), " ").trim()
        private val aliases = mapOf(
            "chat gpt" to "chatgpt", "navegador" to "chrome", "google chrome" to "chrome",
            "zap" to "whatsapp", "whats app" to "whatsapp", "you tube" to "youtube"
        )
        fun appName(name: String): String = aliases[name] ?: name
        private val commands = mapOf(
            Kind.HOME to listOf("inicio", "menu", "aplicativos", "abrir menu", "voltar para o inicio", "mostrar aplicativos", "ir para o inicio"),
            Kind.SETTINGS to listOf("ajustes", "configuracoes", "abrir configuracoes", "abrir os ajustes", "mostrar ajustes", "abrir ajustes"),
            Kind.ENVIRONMENTS to listOf("ambientes", "abrir ambientes", "mostrar ambientes"),
            Kind.GATHER to listOf("reunir", "reunir janelas", "organizar janelas", "junte as janelas", "organize minhas janelas", "organize as janelas", "reunir todas as janelas", "organizar todas as janelas", "reunir as janelas", "organizar as janelas"),
            Kind.RECENTER to listOf("centralizar", "recentralizar", "centralize a tela", "centralizar a tela", "centralizar tudo", "centralize tudo"),
            Kind.BACK to listOf("voltar", "voltar uma tela"),
            Kind.CINEMA to listOf("modo cinema", "cinema"),
            Kind.CINEMA_ON to listOf("ativar modo cinema", "ativar o modo cinema", "entrar no modo cinema", "colocar em tela cheia", "colocar a janela em tela cheia", "ativar tela cheia"),
            Kind.CINEMA_OFF to listOf("sair do modo cinema", "desativar modo cinema", "desativar o modo cinema", "sair da tela cheia"),
            Kind.VOLUME_UP to listOf("aumentar volume", "volume mais", "aumentar o volume", "aumente o volume", "subir o volume"),
            Kind.VOLUME_DOWN to listOf("diminuir volume", "volume menos", "diminuir o volume", "abaixe o volume", "baixar o volume"),
            Kind.NEXT to listOf("proxima pagina", "avancar pagina", "avancar para a proxima pagina"),
            Kind.PREVIOUS to listOf("pagina anterior", "voltar pagina", "voltar para a pagina anterior"),
            Kind.BIGGER to listOf("aumentar janela", "aumentar a janela", "aumente a janela", "deixar a janela maior", "deixar essa janela maior", "aumentar essa tela", "aumentar a tela"),
            Kind.SMALLER to listOf("diminuir janela", "diminuir a janela", "diminuir a tela", "deixar a janela menor", "deixar essa janela menor"),
            Kind.NEARER to listOf("aproximar janela", "aproximar a janela", "trazer a janela para perto", "traga a janela para perto", "trazer essa janela para perto"),
            Kind.FARTHER to listOf("afastar janela", "afastar a janela", "levar a janela para longe", "afaste a janela"),
            Kind.HELP to listOf("ajuda", "comandos", "o que voce sabe fazer", "o que posso falar", "mostrar comandos")
        )
        fun parse(value: String): VoiceCommand {
            var text = normalize(value)
            if (text.length > 160) return VoiceCommand(Kind.UNKNOWN)
            // Only strip explicit politeness and wake-name wrappers; no fuzzy matching of actions.
            repeat(3) {
                text = text.removePrefix("cosmodex ").removePrefix("link ").removePrefix("por favor ")
                    .removePrefix("voce pode ").removePrefix("pode ").removePrefix("eu quero ").removePrefix("quero ")
                    .removeSuffix(" por favor").trim()
            }
            if (Regex("\\b(nao|nunca|sem|exceto)\\b").containsMatchIn(text)) return VoiceCommand(Kind.UNKNOWN)
            for ((kind, phrases) in commands) if (text in phrases) return VoiceCommand(kind)
            val envs = mapOf("lago" to "lago", "lua" to "lua", "dunas" to "dunas", "mundo real" to "mundo real")
            for ((name, arg) in envs) {
                if (text in listOf("mudar para $name", "mudar para o $name", "mudar para a $name", "ir para $name", "selecionar $name", "ambiente $name", "trocar ambiente para $name")) return VoiceCommand(Kind.ENVIRONMENT, arg)
            }
            val prefix = listOf("abrir ", "abra ", "iniciar ", "executar ").firstOrNull { text.startsWith(it) }
            if (prefix != null) {
                val arg = text.removePrefix(prefix).removePrefix("o aplicativo ").removePrefix("a aplicacao ")
                    .removePrefix("aplicativo ").removePrefix("o ").removePrefix("a ").trim()
                if (arg.isNotBlank() && !Regex("\\b(e depois|depois|em seguida|e feche|e abra|e abrir)\\b").containsMatchIn(arg))
                    return VoiceCommand(Kind.OPEN, arg)
            }
            return VoiceCommand(Kind.UNKNOWN)
        }
    }
}
