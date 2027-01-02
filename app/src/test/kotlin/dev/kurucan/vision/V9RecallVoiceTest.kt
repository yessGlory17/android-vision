package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9RecallVoiceTest {
 @Test fun spatialRecall(){assertEquals(VoiceCommand(VoiceCommand.Kind.RECALL_MONITOR,"2"),VoiceCommand.parse("Minerva, traga o monitor dois para mim"));assertEquals(VoiceCommand(VoiceCommand.Kind.RECALL_APP,"spotify"),VoiceCommand.parse("Traga o Spotify para mim"));assertEquals(VoiceCommand.Kind.FOCUS_MONITOR,VoiceCommand.parse("Mostre monitor dois").kind)}
 @Test fun wakeRouting(){assertNotNull(WakePhrase.command("Minerva, traga o Spotify para mim"));assertNull(WakePhrase.command("Minerva, não traga Spotify para mim"))}
}
