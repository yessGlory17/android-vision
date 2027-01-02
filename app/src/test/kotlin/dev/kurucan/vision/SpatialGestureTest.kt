package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class SpatialGestureTest {
    @Test fun deadZonesAndBoundedReach() {
        assertEquals(0f, SpatialGesture.deadZone(.01f, .018f), .0001f)
        assertEquals(-.02f, SpatialGesture.deadZone(-.04f, .02f), .0001f)
        assertEquals(1f, SpatialGesture.reachFactor(1.05f), .0001f)
        assertEquals(1.65f, SpatialGesture.reachFactor(5f), .0001f)
        assertEquals(.65f, SpatialGesture.reachFactor(.1f), .0001f)
        assertFalse(SpatialGesture.intentionalMove(1f, 1f, 1f, true))
        assertTrue(SpatialGesture.intentionalMove(3f, 0f, 1f, true))
        assertEquals(1f, SpatialGesture.resizeFrom(1f, .01f), .0001f)
        assertEquals(1.2f, SpatialGesture.resizeFrom(1f, .118f), .0001f)
    }
    @Test fun lostPinchCancelsRatherThanClicks() {
        val log = StringBuilder()
        val detector = PinchDetector(object : PinchDetector.Sink {
            override fun onHand(tips: FloatArray, closeness: Float, depth: Float, palm: Float) = Unit
            override fun onPinchDown() { log.append("D") }
            override fun onPinchUp() { log.append("U") }
            override fun onPinchCancel() { log.append("C") }
            override fun onHandLost() { log.append("L") }
        })
        repeat(2) { detector.update(FloatArray(10), .1f, .4f) }
        repeat(12) { detector.lost() }
        assertEquals("DCL", log.toString())
    }
}
