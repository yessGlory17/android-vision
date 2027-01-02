package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9WorkspaceVoiceTest {
 @Test fun workspaceActions(){
  val cases=mapOf("ative o modo foco" to VoiceCommand.Kind.FOCUS_ON,"sair do modo foco" to VoiceCommand.Kind.FOCUS_OFF,"conecte os monitores" to VoiceCommand.Kind.GROUP_ON,"separe as janelas" to VoiceCommand.Kind.GROUP_OFF,"traga o dock" to VoiceCommand.Kind.RECALL_DOCK,"traga a janela atual para mim" to VoiceCommand.Kind.RECALL_WINDOW)
  cases.forEach{(phrase,kind)->assertEquals(kind,VoiceCommand.parse("Minerva, $phrase").kind);assertNotNull(WakePhrase.command("Minerva, $phrase"))}
 }
 @Test fun negation(){assertNull(WakePhrase.command("Minerva, não conecte os monitores"));assertNull(WakePhrase.command("Minerva, traga o dock e abra Chrome"))}
}
