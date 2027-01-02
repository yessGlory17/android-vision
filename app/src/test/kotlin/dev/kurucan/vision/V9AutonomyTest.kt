package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9AutonomyTest {
    @Test fun quietRoutineRespectsStayAndWork(){
        val p=V9Personality(9)
        val available=setOf("walk","stretch","heart","greeting","sit_alt","think")
        repeat(60){val choice=p.choose(available,true,true)!!;assertFalse(choice.id in setOf("walk","heart","greeting"))}
    }
    @Test fun repeatedSocialEncounterVaries(){
        val a=V9Behavior(listOf("idle","rc28_aceno","wave","greeting").associateWith{V9Clip(it,it,"test","once","full",8f)})
        assertTrue(a.reactSocial(V9Social.Event.NEAR,emptyList()))
        val first=a.key
        repeat(50){a.tick(100f,true,true,false,emptyList())}
        assertTrue(a.reactSocial(V9Social.Event.NEAR,emptyList()))
        assertNotEquals(first,a.key)
    }
}
