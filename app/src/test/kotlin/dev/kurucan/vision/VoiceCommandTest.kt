package dev.kurucan.vision

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceCommandTest {
    @Test fun parsesPortugueseAccents() {
        assertEquals(VoiceCommand.Kind.NEXT, VoiceCommand.parse("Cosmodex, próxima página!").kind)
        assertEquals(VoiceCommand.Kind.SETTINGS, VoiceCommand.parse("Configurações").kind)
    }
    @Test fun openAppUsesExplicitPrefix() {
        assertEquals(VoiceCommand(VoiceCommand.Kind.OPEN, "chat gpt"), VoiceCommand.parse("Abra Chat GPT"))
        assertEquals(VoiceCommand.Kind.UNKNOWN, VoiceCommand.parse("Chrome").kind)
    }
    @Test fun acceptsNaturalPhrases() {
        assertEquals(VoiceCommand.Kind.GATHER, VoiceCommand.parse("Cosmodex, pode organizar as janelas por favor?").kind)
        assertEquals(VoiceCommand.Kind.BIGGER, VoiceCommand.parse("Quero deixar essa janela maior").kind)
        assertEquals(VoiceCommand(VoiceCommand.Kind.ENVIRONMENT, "praia"), VoiceCommand.parse("Mudar para a praia"))
        assertEquals("whatsapp", VoiceCommand.appName(VoiceCommand.parse("Abra o zap").argument))
        assertEquals(VoiceCommand.Kind.CINEMA_ON, VoiceCommand.parse("Ativar o modo cinema").kind)
    }
    @Test fun rejectsNegatedAndCompoundCommands() {
        assertEquals(VoiceCommand.Kind.UNKNOWN, VoiceCommand.parse("Não abra Chrome").kind)
        assertEquals(VoiceCommand.Kind.UNKNOWN, VoiceCommand.parse("Abrir Chrome e depois feche tudo").kind)
    }
    @Test fun rejectsUnrecognizedCommands() {
        assertEquals(VoiceCommand.Kind.UNKNOWN, VoiceCommand.parse("fechar tudo").kind)
        assertEquals(VoiceCommand.Kind.UNKNOWN, VoiceCommand.parse("abrir").kind)
    }
}
