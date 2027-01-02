package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9MonitorVoiceTest {
 @Test fun monitorNumbers(){assertEquals(VoiceCommand(VoiceCommand.Kind.FOCUS_MONITOR,"2"),VoiceCommand.parse("Minerva, mostre o monitor dois"));assertEquals(VoiceCommand(VoiceCommand.Kind.MINIMIZE_MONITOR,"3"),VoiceCommand.parse("Minimize tela três"));assertEquals(VoiceCommand(VoiceCommand.Kind.FOCUS_MONITOR,"12"),VoiceCommand.parse("Restaure monitor 12"))}
 @Test fun localRouting(){assertNotNull(WakePhrase.command("Minerva, mostre monitor dois"));assertNull(WakePhrase.command("Minerva, não minimize tela três"));assertNull(WakePhrase.command("Minerva, mostre monitor dois e três"))}
}
