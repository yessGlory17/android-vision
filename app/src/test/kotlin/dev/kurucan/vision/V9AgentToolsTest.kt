package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9AgentToolsTest {
    @Test fun explicitCommands(){
        assertNotNull(V9AgentTools.command("Minerva, venha aqui"))
        assertNotNull(V9AgentTools.command("abra Spotify"))
        assertNotNull(V9AgentTools.command("organize as janelas"))
        assertNotNull(V9AgentTools.command("mudar para praia"))
    }
    @Test fun questionsAndNegationsAreNotCommands(){
        for(text in listOf("como abrir Spotify","não abra Spotify","abra Spotify e depois Chrome","mudar para mundo real","qual sua opinião?"))
            assertNull(text,V9AgentTools.command(text))
    }
}
