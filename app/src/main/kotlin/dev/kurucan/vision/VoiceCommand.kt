package dev.kurucan.vision

import java.text.Normalizer
import java.util.Locale

/** Offline, deterministic intent engine. No arbitrary execution or cloud requests. */
data class VoiceCommand(val kind: Kind, val argument: String = "") {
    enum class Kind { OPEN, AUTOMATION, APP_GUIDANCE, SUGGEST_LAYOUT, SMART_LAYOUT, SAVE_CHECKPOINT, RESTORE_CHECKPOINT, APPLY_PRESET, UNDO_PRESET, RESTORE_ROUTINE, SAVE_ROUTINE, WEB_SEARCH, MEDIA_PLAY, MEDIA_PAUSE, MEDIA_NEXT, MEDIA_PREVIOUS, DEVICE_STATUS, BATTERY_STATUS, HEAT_STATUS, LOCATE_APP, LIST_WINDOWS, RECALL_MONITOR, RECALL_APP, FOCUS_ON, FOCUS_OFF, GROUP_ON, GROUP_OFF, RECALL_DOCK, RECALL_WINDOW, FOCUS_MONITOR, MINIMIZE_MONITOR, MINIMIZE, FOCUS_APP, HOME, SETTINGS, ENVIRONMENTS, GATHER, RECENTER, BACK, CINEMA, CINEMA_ON, CINEMA_OFF, VOLUME_UP, VOLUME_DOWN, NEXT, PREVIOUS, BIGGER, SMALLER, NEARER, FARTHER, ENVIRONMENT, HELP, UNKNOWN }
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
            Kind.APP_GUIDANCE to listOf("ajuda com este aplicativo","o que posso fazer neste aplicativo","comandos do aplicativo atual","ajuda com a janela atual"),
            Kind.SUGGEST_LAYOUT to listOf("sugira um layout","qual o melhor layout","recomende um layout"),
            Kind.SMART_LAYOUT to listOf("organize o espaco automaticamente","organize para mim","layout inteligente"),
            Kind.SAVE_CHECKPOINT to listOf("salve minha sessao","salve meu progresso","salve a sessao atual"),
            Kind.RESTORE_CHECKPOINT to listOf("continue de onde paramos","continue de onde parei","restaure minha sessao","recupere a ultima sessao"),
            Kind.UNDO_PRESET to listOf("desfaca o ultimo preset","desfaca o layout","desfazer ultimo layout","volte ao layout anterior"),
            Kind.MEDIA_PLAY to listOf("retome a musica","continue a musica","continue a reproducao","reproduzir musica"),
            Kind.MEDIA_PAUSE to listOf("pause a musica","pausar musica","pause a reproducao"),
            Kind.MEDIA_NEXT to listOf("proxima musica","pule a musica","pule essa musica"),
            Kind.MEDIA_PREVIOUS to listOf("musica anterior","volte a musica anterior"),
            Kind.DEVICE_STATUS to listOf("estado do celular","status do celular","como esta o celular","diagnostico do celular"),
            Kind.BATTERY_STATUS to listOf("quanto de bateria tenho","qual o nivel da bateria","bateria restante","quanto resta de bateria"),
            Kind.HEAT_STATUS to listOf("qual a temperatura do celular","temperatura do celular","o celular esta quente","como esta a temperatura"),
            Kind.LIST_WINDOWS to listOf("quais aplicativos estao abertos","quais janelas estao abertas","liste os monitores","listar janelas"),
            Kind.FOCUS_ON to listOf("ativar modo foco","ative o modo foco","modo concentracao","ativar modo concentracao","isole a janela atual"),
            Kind.FOCUS_OFF to listOf("sair do modo foco","desativar modo foco","desative o modo foco","sair do modo concentracao","mostrar todas as telas"),
            Kind.GROUP_ON to listOf("agrupe as telas","agrupar monitores","agrupar as janelas","conecte os monitores","conectar monitores"),
            Kind.GROUP_OFF to listOf("desagrupe as telas","desagrupar monitores","desconecte os monitores","separe as janelas"),
            Kind.RECALL_DOCK to listOf("traga a barra de aplicativos","recuperar barra de aplicativos","traga o dock","recuperar dock"),
            Kind.RECALL_WINDOW to listOf("traga a janela atual para mim","traga o monitor atual para mim","recuperar janela atual","traga a tela atual para mim"),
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
                text = text.removePrefix("minerva ").removePrefix("cosmodex ").removePrefix("link ").removePrefix("por favor ")
                    .removePrefix("voce pode ").removePrefix("pode ").removePrefix("eu quero ").removePrefix("quero ")
                    .removeSuffix(" por favor").trim()
            }
            if (Regex("\\b(nao|nunca|sem|exceto)\\b").containsMatchIn(text)) return VoiceCommand(Kind.UNKNOWN)
            for ((kind, phrases) in commands) if (text in phrases) return VoiceCommand(kind)
            val locate=listOf("onde esta ","onde fica ").firstOrNull{text.startsWith(it)}
            if(locate!=null){
                val arg=text.removePrefix(locate).removePrefix("o ").removePrefix("a ").trim()
                if(arg.isNotBlank()&&!Regex("\\b(e|depois|como|quando|se)\\b").containsMatchIn(arg))return VoiceCommand(Kind.LOCATE_APP,arg)
            }
            val search=listOf("pesquise por ","pesquise no google ","pesquise ","procure no google ","buscar no google ").firstOrNull{text.startsWith(it)}
            if(search!=null){
                val query=text.removePrefix(search).trim()
                if(V9WebSearch.url(query)!=null&&!Regex("\\b(e depois|depois|em seguida)\\b").containsMatchIn(query))return VoiceCommand(Kind.WEB_SEARCH,query)
            }
            val automation=mapOf("prepare meu trabalho" to "WORK","prepare meu momento pessoal" to "PERSONAL","prepare minha producao" to "CREATE")
            automation[text]?.let{return VoiceCommand(Kind.AUTOMATION,it)}
            val presets=mapOf(
                "programacao" to "CODE","producao" to "PRODUCTION","leitura" to "READING","entretenimento" to "MEDIA"
            )
            for((name,id) in presets){
                if(text in listOf("ative o layout $name","layout de $name","modo $name","organize para $name"))return VoiceCommand(Kind.APPLY_PRESET,id)
            }
            val routines=listOf("trabalho","pessoal","producao")
            for((slot,name) in routines.withIndex()){
                if(text in listOf("restaure o espaco $name","ative a rotina $name","abra meu espaco $name","restaurar rotina $name"))return VoiceCommand(Kind.RESTORE_ROUTINE,slot.toString())
                if(text in listOf("salve a rotina $name","salvar rotina $name","salve este espaco como $name"))return VoiceCommand(Kind.SAVE_ROUTINE,slot.toString())
            }
            if(text=="vamos trabalhar")return VoiceCommand(Kind.RESTORE_ROUTINE,"0")
            if(text=="modo pessoal")return VoiceCommand(Kind.RESTORE_ROUTINE,"1")
            if(text=="vamos produzir")return VoiceCommand(Kind.RESTORE_ROUTINE,"2")
            val envs = mapOf("praia" to "praia", "cinema" to "cinema", "loft" to "loft", "mundo real" to "mundo real")
            for ((name, arg) in envs) {
                if (text in listOf("mudar para $name", "mudar para o $name", "mudar para a $name", "ir para $name", "selecionar $name", "ambiente $name", "trocar ambiente para $name")) return VoiceCommand(Kind.ENVIRONMENT, arg)
            }
            val monitor=Regex("^(?:mostre|traga|restaure|selecione|minimize|minimizar|recupere) (?:o |a )?(?:monitor|tela|janela) (\\d{1,2}|um|uma|dois|duas|tres|quatro|cinco|seis|sete|oito|nove|dez)(?: para mim)?$").matchEntire(text)
            if(monitor!=null){
                val token=monitor.groupValues[1]
                val number=token.toIntOrNull()?:mapOf("um" to 1,"uma" to 1,"dois" to 2,"duas" to 2,"tres" to 3,"quatro" to 4,"cinco" to 5,"seis" to 6,"sete" to 7,"oito" to 8,"nove" to 9,"dez" to 10)[token]
                if(number!=null&&number in 1..99)return VoiceCommand(if(text.startsWith("minimiz"))Kind.MINIMIZE_MONITOR else if(text.startsWith("recupere")||text.endsWith(" para mim"))Kind.RECALL_MONITOR else Kind.FOCUS_MONITOR,number.toString())
                return VoiceCommand(Kind.UNKNOWN)
            }
            if(text.startsWith("traga ")&&text.endsWith(" para mim")){
                val arg=text.removePrefix("traga ").removeSuffix(" para mim").removePrefix("o ").removePrefix("a ").trim()
                if(arg.isNotBlank()&&!Regex("\\b(e|depois|como|quando|se)\\b").containsMatchIn(arg))return VoiceCommand(Kind.RECALL_APP,arg)
            }
            for((kind,verbs) in listOf(Kind.MINIMIZE to listOf("minimize","minimizar","oculte a janela do"),Kind.FOCUS_APP to listOf("mostre","restaure","restaurar","traga"))){
                val verb=verbs.firstOrNull{text.startsWith("$it ")}?:continue
                val arg=text.removePrefix("$verb ").removePrefix("a janela do ").removePrefix("a janela da ").removePrefix("o aplicativo ").removePrefix("o ").removePrefix("a ").trim()
                if(arg.isNotBlank()&&!Regex("\\b(e|depois|como|quando|se)\\b").containsMatchIn(arg))return VoiceCommand(kind,arg)
            }
            val prefix = listOf("abrir ", "abra ", "abre ", "iniciar ", "inicie ", "executar ", "execute ", "lance ", "coloque ").firstOrNull { text.startsWith(it) }
            if (prefix != null) {
                val arg = text.removePrefix(prefix).removePrefix("o aplicativo ").removePrefix("a aplicacao ").removePrefix("o app ").removePrefix("app ")
                    .removePrefix("aplicativo ").removePrefix("o ").removePrefix("a ").trim()
                if (arg.isNotBlank() && !Regex("\\b(nao|nunca|como|porque|quando|se|depois|feche|fecha|e)\\b").containsMatchIn(arg) && !Regex("\\b(e depois|depois|em seguida|e feche|e abra|e abrir)\\b").containsMatchIn(arg))
                    return VoiceCommand(Kind.OPEN, arg)
            }
            return VoiceCommand(Kind.UNKNOWN)
        }
    }
}
