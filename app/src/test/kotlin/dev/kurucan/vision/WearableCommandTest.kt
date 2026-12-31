package dev.kurucan.vision

import org.junit.Assert.assertEquals
import org.junit.Test

class WearableCommandTest {
    @Test fun localQueries() {
        assertEquals(WearableCommand.Kind.TIME, WearableCommand.parse("Link, que horas são?"))
        assertEquals(WearableCommand.Kind.BATTERY, WearableCommand.parse("Quanto tenho de bateria?"))
        assertEquals(WearableCommand.Kind.DATE, WearableCommand.parse("Que dia é hoje?"))
    }
    @Test fun doesNotLaunchAppsOrGuessNegation() {
        assertEquals(WearableCommand.Kind.UNKNOWN, WearableCommand.parse("Abra WhatsApp"))
        assertEquals(WearableCommand.Kind.UNKNOWN, WearableCommand.parse("Não parar"))
        assertEquals(WearableCommand.Kind.STOP, WearableCommand.parse("Cancelar"))
    }
}
