package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9AppVoiceTest{
    @Test fun naturalCommands(){
        assertEquals(VoiceCommand.Kind.OPEN,VoiceCommand.parse("Minerva, abre o Spotify").kind)
        assertEquals("spotify",V9AppVoice.name("Spotifai"))
        assertEquals(listOf(1),V9AppVoice.matches("chat g p t",listOf("Chrome","ChatGPT")))
    }
    @Test fun ambiguityAndNoGuess(){
        assertEquals(listOf(0,1),V9AppVoice.matches("WhatsApp",listOf("WhatsApp pessoal","WhatsApp Business")))
        assertTrue(V9AppVoice.matches("netflix",listOf("Chrome")).isEmpty())
        assertEquals(VoiceCommand.Kind.UNKNOWN,VoiceCommand.parse("Abra Chrome e Spotify").kind)
    }
}
