package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9DeviceVoiceTest {
 @Test fun deviceQuestions(){
  assertEquals(VoiceCommand.Kind.HEAT_STATUS,VoiceCommand.parse("Minerva, qual a temperatura do celular?").kind)
  assertEquals(VoiceCommand.Kind.BATTERY_STATUS,VoiceCommand.parse("Quanto resta de bateria?").kind)
  assertEquals(VoiceCommand.Kind.DEVICE_STATUS,VoiceCommand.parse("Como está o celular?").kind)
  assertNotNull(WakePhrase.command("Minerva, como está o celular?"))
 }
 @Test fun rejectsMixedRequests(){assertNull(WakePhrase.command("Minerva, como está o celular e abra Chrome"))}
}
