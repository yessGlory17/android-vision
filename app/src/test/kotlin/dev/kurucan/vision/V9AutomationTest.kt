package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9AutomationTest {
 @Test fun explicitMacros(){
  assertEquals(VoiceCommand(VoiceCommand.Kind.AUTOMATION,"WORK"),VoiceCommand.parse("Minerva, prepare meu trabalho"))
  assertEquals(V9ActivityProfile.QUIET,V9Automation.resolve("WORK")?.profile)
  assertEquals(2,V9Automation.resolve("CREATE")?.slot)
  assertNotNull(WakePhrase.command("Minerva, prepare minha produção"))
  assertNull(WakePhrase.command("Minerva, não prepare meu trabalho"))
  assertNull(V9Automation.resolve("unknown"))
 }
}
