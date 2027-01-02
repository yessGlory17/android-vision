package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9ProfileVoiceTest {
 @Test fun profiles(){
  val cases=mapOf("fique discreta" to V9VoiceCommand.Action.PROFILE_QUIET,"modo natural" to V9VoiceCommand.Action.PROFILE_NATURAL,"fique mais animada" to V9VoiceCommand.Action.PROFILE_ACTIVE,"como você está" to V9VoiceCommand.Action.PRESENCE_STATUS)
  cases.forEach{(phrase,action)->assertEquals(action,V9VoiceCommand.parse("Minerva, $phrase"));assertNotNull(WakePhrase.command("Minerva, $phrase"))}
 }
 @Test fun rejectsNegated(){assertNull(WakePhrase.command("Minerva, não fique discreta"));assertNull(WakePhrase.command("Minerva, como você está e abra Chrome"))}
}
