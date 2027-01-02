package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9PresetVoiceTest {
 @Test fun layouts(){
  val cases=mapOf("modo programação" to "CODE","ative o layout produção" to "PRODUCTION","modo leitura" to "READING","modo entretenimento" to "MEDIA")
  cases.forEach{(phrase,id)->assertEquals(VoiceCommand(VoiceCommand.Kind.APPLY_PRESET,id),VoiceCommand.parse("Minerva, $phrase"));assertNotNull(WakePhrase.command("Minerva, $phrase"))}
  assertEquals(VoiceCommand.Kind.UNDO_PRESET,VoiceCommand.parse("desfaça o layout").kind)
 }
 @Test fun preservesRoutineAndRejectsCompound(){assertEquals(VoiceCommand.Kind.RESTORE_ROUTINE,VoiceCommand.parse("vamos produzir").kind);assertNull(WakePhrase.command("Minerva, não ative o layout leitura"));assertNull(WakePhrase.command("Minerva, modo leitura e abra Chrome"))}
}
