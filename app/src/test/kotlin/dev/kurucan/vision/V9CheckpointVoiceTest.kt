package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9CheckpointVoiceTest {
 @Test fun checkpointCommands(){
  assertEquals(VoiceCommand.Kind.SAVE_CHECKPOINT,VoiceCommand.parse("Minerva, salve minha sessão").kind)
  assertEquals(VoiceCommand.Kind.RESTORE_CHECKPOINT,VoiceCommand.parse("Continue de onde paramos").kind)
  assertNotNull(WakePhrase.command("Minerva, continue de onde paramos"))
 }
 @Test fun noNegationOrCompound(){
  assertNull(WakePhrase.command("Minerva, não salve minha sessão"))
  assertNull(WakePhrase.command("Minerva, salve minha sessão e abra Chrome"))
 }
}
