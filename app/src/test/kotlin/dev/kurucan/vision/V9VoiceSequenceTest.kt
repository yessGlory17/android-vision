package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9VoiceSequenceTest {
 @Test fun explicitSequence(){assertEquals(3,V9VoiceSequence.parse("abra Spotify, abra Chrome e organize minhas janelas")?.size);assertNotNull(WakePhrase.command("Minerva, abra Spotify, abra Chrome e organize minhas janelas"))}
 @Test fun rejectIncompleteAndNegated(){assertNull(V9VoiceSequence.parse("abra Chrome e Spotify"));assertNull(V9VoiceSequence.parse("abra Chrome e não abra Spotify"));assertNull(V9VoiceSequence.parse("abra Chrome e feche Spotify"));assertNull(V9VoiceSequence.parse("organize minhas janelas e abra Chrome"))}
}
