package dev.kurucan.vision

/** Explicit companion commands; never intercept general app or window commands. */
object V9VoiceCommand {
    enum class Action { PROFILE_QUIET, PROFILE_NATURAL, PROFILE_ACTIVE, PRESENCE_STATUS, FOLLOW_LEFT, FOLLOW_RIGHT, FOLLOW_AUTO, FOLLOW_CLOSE, FOLLOW_NORMAL, FOLLOW_FAR, DANCE_ALL, DANCE_FAVORITES, DANCE_NEXT, MUSIC_ON, MUSIC_OFF, COME, FOLLOW, STAY, DANCE, SIT, WAVE, HEART, HUG, KISS, STOP, SHOW, HIDE, ASIDE, SLOT1, SLOT2, SLOT3, HELP }
    private val phrases=mapOf(
        Action.PROFILE_QUIET to listOf("fique discreta","modo discreto","seja discreta"),
        Action.PROFILE_NATURAL to listOf("modo natural","volte ao normal"),
        Action.PROFILE_ACTIVE to listOf("fique mais animada","modo animado","seja mais animada"),
        Action.PRESENCE_STATUS to listOf("como voce esta","qual seu estado","o que voce esta fazendo","qual sua energia"),
        Action.FOLLOW_LEFT to listOf("fique a minha esquerda","me acompanhe pela esquerda","fique do meu lado esquerdo"),
        Action.FOLLOW_RIGHT to listOf("fique a minha direita","me acompanhe pela direita","fique do meu lado direito"),
        Action.FOLLOW_AUTO to listOf("escolha o lado","acompanhe do lado automatico"),
        Action.FOLLOW_CLOSE to listOf("me acompanhe de perto","fique mais perto de mim"),
        Action.FOLLOW_NORMAL to listOf("acompanhe na distancia normal","distancia normal"),
        Action.FOLLOW_FAR to listOf("me acompanhe de longe","fique mais afastada"),
        Action.DANCE_ALL to listOf("dance todas as dancas","inicie a sequencia de dancas","dance em loop"),
        Action.DANCE_FAVORITES to listOf("dance minhas favoritas","dance as favoritas","inicie as dancas favoritas"),
        Action.DANCE_NEXT to listOf("proxima danca","pule essa danca","troque de danca"),
        Action.MUSIC_ON to listOf("dance com a musica","ative a danca automatica","dancar com musica"),
        Action.MUSIC_OFF to listOf("desative a danca automatica","pare de dancar com a musica"),
        Action.COME to listOf("venha aqui","vem aqui","venha ate mim","vem pra perto","chegue mais perto"),
        Action.FOLLOW to listOf("me acompanhe","me siga","fique comigo"),
        Action.STAY to listOf("fique aqui","fica aqui"),
        Action.DANCE to listOf("dance","danca","dancar"),
        Action.SIT to listOf("sente se","sente","sentar","senta"),
        Action.WAVE to listOf("acene","de um oi","cumprimente"),
        Action.HEART to listOf("mande um coracao","faca um coracao"),
        Action.HUG to listOf("me abrace","abraco"),
        Action.KISS to listOf("mande um beijo","beijo"),
        Action.STOP to listOf("pare de dancar","pare a animacao","pare"),
        Action.SHOW to listOf("apareca","mostrar personagem","mostre se"),
        Action.HIDE to listOf("ocultar personagem","esconda se"),
        Action.ASIDE to listOf("libere os monitores","va para o lado"),
        Action.SLOT1 to listOf("va para posicao 1","va para posicao um","posicao favorita um"),
        Action.SLOT2 to listOf("va para posicao 2","va para posicao dois","posicao favorita dois"),
        Action.SLOT3 to listOf("va para posicao 3","va para posicao tres","posicao favorita tres"),
        Action.HELP to listOf("comandos da personagem","ajuda da personagem")
    )
    fun parse(raw:String):Action? {
        var value=VoiceCommand.normalize(raw)
        if(value.length>160)return null
        repeat(3){
            value=value.removePrefix("minerva ").removePrefix("por favor ").removePrefix("voce pode ").removePrefix("pode ").removeSuffix(" por favor").trim()
        }
        return phrases.entries.firstOrNull{value in it.value}?.key
    }
}
