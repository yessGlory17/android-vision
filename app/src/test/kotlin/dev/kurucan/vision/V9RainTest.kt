package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9RainTest{
 @Test fun thermalBudget(){assertEquals(1f,V9Rain.intensity(2,0,false),0f);assertEquals(.5f,V9Rain.intensity(2,1,false),0f);assertEquals(0f,V9Rain.intensity(2,2,false),0f);assertEquals(0f,V9Rain.intensity(2,0,true),0f)}
 @Test fun settingsBounded(){assertEquals(0f,V9Rain.intensity(-1,0,false),0f);assertEquals(1f,V9Rain.intensity(10,0,false),0f)}
}
