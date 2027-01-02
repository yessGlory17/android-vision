package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9PositionVoiceTest {
 @Test fun followPreferences(){
  val cases=mapOf("me acompanhe pela esquerda" to V9VoiceCommand.Action.FOLLOW_LEFT,"fique à minha direita" to V9VoiceCommand.Action.FOLLOW_RIGHT,"escolha o lado" to V9VoiceCommand.Action.FOLLOW_AUTO,"me acompanhe de perto" to V9VoiceCommand.Action.FOLLOW_CLOSE,"distância normal" to V9VoiceCommand.Action.FOLLOW_NORMAL,"fique mais afastada" to V9VoiceCommand.Action.FOLLOW_FAR)
  cases.forEach{(phrase,action)->assertEquals(action,V9VoiceCommand.parse("Minerva, $phrase"));assertNotNull(WakePhrase.command("Minerva, $phrase"))}
 }
 @Test fun negation(){assertNull(WakePhrase.command("Minerva, não fique mais afastada"))}
}
