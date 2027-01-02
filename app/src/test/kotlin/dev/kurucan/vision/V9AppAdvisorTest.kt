package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9AppAdvisorTest{
 @Test fun contextualGuidance(){assertTrue(V9AppAdvisor.commands("com.spotify.music").contains("Próxima música"));assertTrue(V9AppAdvisor.commands("com.android.chrome").contains("Modo leitura"));assertTrue(V9AppAdvisor.commands("unknown").contains("Sugira um layout"))}
 @Test fun voiceRouting(){assertNotNull(WakePhrase.command("Minerva, ajuda com este aplicativo"));assertNull(WakePhrase.command("Minerva, não dê ajuda com este aplicativo"))}
}
