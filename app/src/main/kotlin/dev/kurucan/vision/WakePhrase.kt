package dev.kurucan.vision

/** Bounded foreground experiment, not an always-on hotword service. */
object WakePhrase {
    const val SESSION_MS = 60_000L
    const val MAX_ATTEMPTS = 4
    fun matches(raw: String): Boolean = VoiceCommand.normalize(raw) in setOf("ei link", "hey link")
}
