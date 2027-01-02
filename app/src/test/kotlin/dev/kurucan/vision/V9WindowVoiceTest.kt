package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9WindowVoiceTest{
 @Test fun namedWindow(){assertEquals(VoiceCommand(VoiceCommand.Kind.MINIMIZE,"spotify"),VoiceCommand.parse("Minerva, minimize o Spotify"));assertEquals(VoiceCommand(VoiceCommand.Kind.FOCUS_APP,"chrome"),VoiceCommand.parse("Restaure o Chrome"))}
 @Test fun explicitWake(){assertNotNull(WakePhrase.command("Minerva, minimize Spotify"));assertNull(WakePhrase.command("Minerva, não minimize Spotify"));assertNull(WakePhrase.command("Minerva, minimize Spotify e Chrome"))}
}
