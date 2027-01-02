package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class MotionPolicyTest {
    @Test fun fadeInOutAndClamp() {
        assertEquals(0f,MotionPolicy.opacity(0f,false,1f),0f)
        assertEquals(1f,MotionPolicy.opacity(.999f,true,.1f),0f)
        assertEquals(0f,MotionPolicy.opacity(.001f,false,.1f),0f)
        assertTrue(MotionPolicy.opacity(.5f,true,.2f)>.5f)
        assertTrue(MotionPolicy.opacity(.5f,false,.2f)<.5f)
    }
    @Test fun equivalentElapsedTimeAcrossRefreshRates() {
        fun fade(frames:Int):Float {
            var a=0f
            repeat(frames) { a=MotionPolicy.opacity(a,true,MotionPolicy.windowEase(.12f/frames,true)) }
            return a
        }
        assertEquals(fade(7),fade(14),.0001f)
        assertEquals(0f,MotionPolicy.ease(Float.NaN,24f),0f)
        assertEquals(0f,MotionPolicy.ease(-1f,24f),0f)
    }
    @Test fun ordinaryMouseClickHoldsPoseButGesturesDoNot() {
        assertTrue(MotionPolicy.holdPose(true,true,false,false))
        assertFalse(MotionPolicy.holdPose(true,true,true,false))
        assertFalse(MotionPolicy.holdPose(true,true,false,true))
        assertFalse(MotionPolicy.holdPose(false,true,false,false))
        assertFalse(MotionPolicy.holdPose(true,false,false,false))
    }
}
