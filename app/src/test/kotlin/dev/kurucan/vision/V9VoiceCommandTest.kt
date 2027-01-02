package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class V9VoiceCommandTest {
    @Test fun portugueseCommands(){
        assertEquals(V9VoiceCommand.Action.COME,V9VoiceCommand.parse("Minerva, venha até mim, por favor"))
        assertEquals(V9VoiceCommand.Action.SIT,V9VoiceCommand.parse("Minerva, sente-se"))
        assertEquals(V9VoiceCommand.Action.SLOT2,V9VoiceCommand.parse("Vá para posição dois"))
        assertEquals(V9VoiceCommand.Action.DANCE,V9VoiceCommand.parse("Dance"))
    }
    @Test fun doesNotInterceptOtherCommands(){
        for(raw in listOf("não dance","abra Spotify","aumentar janela","modo cinema","Minerva, dance e abra Chrome","abrir menu"))assertNull(V9VoiceCommand.parse(raw))
    }
}
