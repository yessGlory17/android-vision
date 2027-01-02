package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class V9PersonalityTest{
    @Test fun varietyAvoidsRecentActions(){
        val p=V9Personality(8)
        val ids=setOf("walk","stretch","think","sit_floor","wave","shy","sleep")
        val sequence=List(30){p.choose(ids,false,false)!!.id}
        assertEquals("walk",sequence.first())
        assertTrue(sequence.toSet().size>=5)
        for(i in 3 until sequence.size)assertFalse(sequence[i] in sequence.subList(i-3,i))
    }
    @Test fun fixedPositionAndBusyContextAreRespected(){
        val p=V9Personality(9)
        repeat(20){
            val c=p.choose(setOf("walk","stretch","think","sit_floor"),true,true)!!
            assertNotEquals("walk",c.id)
            assertTrue(c.nextDelay in 22000f..38000f)
        }
        assertNull(p.choose(setOf("walk"),true,false))
    }
}
