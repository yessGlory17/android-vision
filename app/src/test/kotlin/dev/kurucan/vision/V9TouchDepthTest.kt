package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9TouchDepthTest {
    @Test fun pinchOutApproaches(){assertEquals(1.5f,V9TouchDepth.distance(3f,2f),.001f)}
    @Test fun pinchInRetreats(){assertEquals(6f,V9TouchDepth.distance(3f,.5f),.001f)}
    @Test fun boundedAndInvalid(){assertEquals(.9f,V9TouchDepth.distance(1f,10f),.001f);assertEquals(3f,V9TouchDepth.distance(3f,Float.NaN),.001f)}
}
