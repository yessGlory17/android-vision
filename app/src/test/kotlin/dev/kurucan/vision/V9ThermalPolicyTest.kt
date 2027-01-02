package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class V9ThermalPolicyTest{
    @Test fun normalAndWarmBudgets(){
        val cool=V9ThermalPolicy.budget(0,false)
        assertTrue(cool.preview&&cool.dissolve&&cool.routine&&cool.dance)
        val warm=V9ThermalPolicy.budget(1,false)
        assertTrue(warm.preview&&warm.routine)
        assertFalse(warm.dissolve)
        assertTrue(warm.dance)
        assertTrue(warm.mediaPollMs>cool.mediaPollMs)
    }
    @Test fun hotOrLowMemoryDisablesOptionalWork(){
        for(b in listOf(V9ThermalPolicy.budget(2,false),V9ThermalPolicy.budget(0,true),V9ThermalPolicy.budget(3,false))){
            assertFalse(b.preview||b.dissolve||b.routine||b.dance)
        }
    }
}
