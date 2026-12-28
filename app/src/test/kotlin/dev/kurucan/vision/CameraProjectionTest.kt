package dev.kurucan.vision

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraProjectionTest {
    private val main = CameraProjection(6.4f, 4.8f, 4.8f)

    @Test fun nativeAspectKeepsSensorCoverage() {
        assertArrayEquals(floatArrayOf(0.75f, 1f, 0.5f, 0.5f), main.forImage(640, 480, 0), 1e-5f)
    }

    @Test fun widescreenCropsHeightWithoutInventingHorizontalCoverage() {
        assertArrayEquals(floatArrayOf(0.75f, 4f / 3f, 0.5f, 0.5f), main.forImage(1920, 1080, 0), 1e-5f)
    }

    @Test fun squareStreamCropsWidth() {
        assertArrayEquals(floatArrayOf(1f, 1f, 0.5f, 0.5f), main.forImage(480, 480, 0), 1e-5f)
    }

    @Test fun portraitAndReverseLandscapeUseMatchingAxes() {
        assertArrayEquals(floatArrayOf(1f, 0.75f, 0.5f, 0.5f), main.forImage(640, 480, 90), 1e-5f)
        assertArrayEquals(main.forImage(640, 480, 90), main.forImage(640, 480, 270), 1e-5f)
        assertArrayEquals(main.forImage(640, 480, 0), main.forImage(640, 480, 180), 1e-5f)
    }

    @Test fun widerLensPlacesSamePixelAtWiderAngle() {
        val wide = main.copy(focalLength = main.focalLength / 2)
        assertTrue(wide.coverage > main.coverage)
        val narrowRay = (0.8f - 0.5f) / main.forImage(640, 480, 0)[0]
        val wideRay = (0.8f - 0.5f) / wide.forImage(640, 480, 0)[0]
        assertEquals(narrowRay * 2, wideRay, 1e-5f)
    }
}
