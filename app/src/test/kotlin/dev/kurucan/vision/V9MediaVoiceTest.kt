package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9MediaVoiceTest {
 @Test fun commands(){
  val cases=mapOf("pause a música" to VoiceCommand.Kind.MEDIA_PAUSE,"retome a música" to VoiceCommand.Kind.MEDIA_PLAY,"próxima música" to VoiceCommand.Kind.MEDIA_NEXT,"música anterior" to VoiceCommand.Kind.MEDIA_PREVIOUS)
  cases.forEach{(phrase,kind)->assertEquals(kind,VoiceCommand.parse(phrase).kind);assertNotNull(WakePhrase.command("Minerva, $phrase"))}
 }
 @Test fun noAccidentalToggle(){assertNull(WakePhrase.command("Minerva, não pause a música"));assertNull(WakePhrase.command("Minerva, pause a música e abra Chrome"))}
}
