package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9LoftTest {
 @Test fun catalogAndVoice(){assertEquals(WorldCatalog.LOFT,WorldCatalog.normalize(4));assertTrue(WorldCatalog.LOFT in WorldCatalog.virtual);assertEquals(VoiceCommand(VoiceCommand.Kind.ENVIRONMENT,"loft"),VoiceCommand.parse("Minerva, ir para o loft".replace("para o","para")));assertNotNull(WakePhrase.command("Minerva, mudar para o loft"))}
}
