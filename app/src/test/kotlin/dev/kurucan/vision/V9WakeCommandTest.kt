package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9WakeCommandTest{
 @Test fun wakeAndCommand(){assertTrue(WakePhrase.matches("Ei, Minerva"));assertEquals("abre o spotify",WakePhrase.command("Ei, Minerva, abre o Spotify"));assertEquals("me acompanhe",WakePhrase.command("Minerva, me acompanhe"))}
 @Test fun rejectUnaddressedOrUnsafe(){assertNull(WakePhrase.command("abra o Spotify"));assertNull(WakePhrase.command("Minerva, não abra o Spotify"));assertNull(WakePhrase.command("Minerva, abra Chrome e Spotify"))}
 @Test fun legacy(){assertTrue(WakePhrase.matches("Ei, Link"))}
}
