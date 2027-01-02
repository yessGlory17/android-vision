package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9WebSearchTest {
 @Test fun queryEncoding(){assertEquals("https://www.google.com/search?q=a%26b+%3B",V9WebSearch.url("a&b ;"));assertNull(V9WebSearch.url(" "))}
 @Test fun voiceSearch(){assertEquals(VoiceCommand(VoiceCommand.Kind.WEB_SEARCH,"realidade virtual"),VoiceCommand.parse("Minerva, pesquise por realidade virtual"));assertNotNull(WakePhrase.command("Minerva, pesquise realidade virtual"));assertNull(WakePhrase.command("Minerva, não pesquise realidade virtual"))}
}
