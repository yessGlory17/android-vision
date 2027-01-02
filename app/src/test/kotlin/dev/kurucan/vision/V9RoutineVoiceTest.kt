package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9RoutineVoiceTest {
 @Test fun restoresSavedSlots(){
  assertEquals(VoiceCommand(VoiceCommand.Kind.RESTORE_ROUTINE,"0"),VoiceCommand.parse("Minerva, vamos trabalhar"))
  assertEquals(VoiceCommand(VoiceCommand.Kind.RESTORE_ROUTINE,"2"),VoiceCommand.parse("Vamos produzir"))
  assertEquals(VoiceCommand(VoiceCommand.Kind.SAVE_ROUTINE,"1"),VoiceCommand.parse("Salve a rotina pessoal"))
  assertNotNull(WakePhrase.command("Minerva, vamos trabalhar"))
 }
 @Test fun rejectsAmbiguous(){assertNull(WakePhrase.command("Minerva, não salve a rotina pessoal"));assertNull(WakePhrase.command("Minerva, vamos trabalhar e abra Spotify"))}
}
