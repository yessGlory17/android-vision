package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9PreferenceAdaptationTest {
 @Test fun boundedBoost(){assertEquals(4,V9BehaviorMemory.weighted(4,1));assertEquals(7,V9BehaviorMemory.weighted(4,1000));assertEquals(0,V9BehaviorMemory.weighted(0,1000))}
 @Test fun respectsContext(){val p=V9Personality();repeat(40){val choice=p.choose(setOf("walk","heart","stretch"),true,true,null,mapOf("walk" to 1000,"heart" to 1000));assertEquals("stretch",choice?.id)}}
}
