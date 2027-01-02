package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9AtmosphereTest{
 @Test fun modes(){assertEquals(V9Atmosphere.DAY,V9Atmosphere.from(-1));assertEquals(V9Atmosphere.NIGHT,V9Atmosphere.from(9));assertTrue(V9Atmosphere.NIGHT.shade<V9Atmosphere.SUNSET.shade);assertEquals(1f,V9Atmosphere.DAY.shade,0f)}
}
