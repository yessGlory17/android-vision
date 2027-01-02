package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9SkyPaletteTest{
 @Test fun preservesDayAndBounds(){assertEquals(0f,V9Atmosphere.DAY.skyBlend,0f);assertEquals(1f,V9Atmosphere.SUNSET.skyWarmth,0f);assertEquals(0f,V9Atmosphere.NIGHT.skyWarmth,0f);V9Atmosphere.values().forEach{assertTrue(it.skyBlend in 0f..1f)}}
}
