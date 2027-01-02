package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9LocateVoiceTest {
 @Test fun queries(){assertEquals(VoiceCommand(VoiceCommand.Kind.LOCATE_APP,"spotify"),VoiceCommand.parse("Minerva, onde está o Spotify?"));assertEquals(VoiceCommand.Kind.LIST_WINDOWS,VoiceCommand.parse("Quais aplicativos estão abertos?").kind);assertNotNull(WakePhrase.command("Minerva, onde está o Spotify?"))}
 @Test fun rejectsCompound(){assertNull(WakePhrase.command("Minerva, onde está Spotify e Chrome"))}
}
