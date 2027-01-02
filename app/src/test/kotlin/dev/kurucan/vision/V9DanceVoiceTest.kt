package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9DanceVoiceTest {
 @Test fun danceCommands(){
  val cases=mapOf("dance em loop" to V9VoiceCommand.Action.DANCE_ALL,"dance minhas favoritas" to V9VoiceCommand.Action.DANCE_FAVORITES,"próxima dança" to V9VoiceCommand.Action.DANCE_NEXT,"dance com a música" to V9VoiceCommand.Action.MUSIC_ON,"desative a dança automática" to V9VoiceCommand.Action.MUSIC_OFF)
  cases.forEach{(phrase,action)->assertEquals(action,V9VoiceCommand.parse("Minerva, $phrase"));assertNotNull(WakePhrase.command("Minerva, $phrase"))}
 }
 @Test fun rejectsNegation(){assertNull(WakePhrase.command("Minerva, não dance em loop"));assertNull(WakePhrase.command("Minerva, dance e abra Spotify"))}
}
