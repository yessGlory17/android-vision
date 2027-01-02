package dev.kurucan.vision

import dev.kurucan.vision.ThermalGuard.Level
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class CoreTest {
    // Poco F5: 2400x1080, 395 ppi
    private val lens = LensGeometry(0.1543f, 0.0694f, 0.063f, 0.042f, 1f)

    @Test fun lensCenterShowsStraightAhead() {
        val uv = FloatArray(2)
        lens.leftEyeUv((0.1543f - 0.063f) / 0.1543f, 0.5f, uv)
        assertEquals(lens.outer / (lens.outer + lens.inner), uv[0], 1e-3f)
        assertEquals(0.5f, uv[1], 1e-3f)
    }

    @Test fun distortionGrowsTowardsEdge() {
        assertTrue(lens.distort(0.5f) / 0.5f > lens.distort(0.1f) / 0.1f)
        assertTrue(lens.vertical in 1.0f..1.2f)
    }

    @Test fun uprightLandscapePhoneLooksForward() {
        // Phone upright: rotated 90 degrees about x, then counter-clockwise for landscape.
        // Device->world: x_device up (0,0,1), y_device left (-1,0,0), z_device toward viewer (0,-1,0).
        val r = floatArrayOf(0f, 0f, 1f, 0f, -1f, 0f, 0f, 0f, 0f, -1f, 0f, 0f, 0f, 0f, 0f, 1f)
        val out = FloatArray(16)
        HeadTracker.headFromDevice(r, 1 /* ROTATION_90 */, out)
        val identity = FloatArray(16) { if (it % 5 == 0) 1f else 0f }
        assertArrayEquals(identity, out, 1e-5f)
    }

    @Test fun gyroPredictionMatchesRotation() {
        val out = FloatArray(4)
        HeadTracker.integrate(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 0f, 2f), 0.05f, out)
        assertArrayEquals(floatArrayOf(0f, 0f, sin(0.05f), cos(0.05f)), out, 1e-5f)
    }

    @Test fun pinchClicksOnceAndSurvivesShortLoss() {
        val log = StringBuilder()
        val p = PinchDetector(object : PinchDetector.Sink {
            override fun onHand(tips: FloatArray, closeness: Float, depth: Float, palm: Float) = assertTrue(closeness in 0f..1f)
            override fun onPinchDown() { log.append("D") }
            override fun onPinchUp() { log.append("U") }
            override fun onHandLost() { log.append("L") }
        })
        fun gap(vararg g: Float) = g.forEach { p.update(FloatArray(10), it, 0.4f) }
        gap(0.9f, 0.2f, 0.9f) // single-frame noise
        assertEquals("", log.toString())
        gap(0.2f, 0.2f, 0.40f, 0.40f, 0.6f, 0.2f) // values between thresholds and a single open frame don't release
        p.lost(); p.lost(); gap(0.2f)
        assertEquals("D", log.toString())
        gap(0.6f, 0.6f)
        assertEquals("DU", log.toString())
        gap(0.2f, 0.2f); repeat(14) { p.lost() }
        assertEquals("DUDUL", log.toString())
    }

    @Test fun wallPolygonAreaAndInside() {
        val square = floatArrayOf(-1f, -1f, 1f, -1f, 1f, 1f, -1f, 1f)
        assertEquals(4f, Geometry.area(square), 1e-5f)
        assertTrue(Geometry.inside(square, 0.9f, -0.9f))
        assertTrue(!Geometry.inside(square, 1.1f, 0f))
    }

    @Test fun panelDirectionLeftAndUpArePositive() {
        val d = FloatArray(3)
        Panel.direction(0f, 0f, d)
        assertArrayEquals(floatArrayOf(0f, 0f, -1f), d, 1e-5f)
        Panel.direction(90f, 0f, d)
        assertArrayEquals(floatArrayOf(-1f, 0f, 0f), d, 1e-5f)
        Panel.direction(0f, 90f, d)
        assertArrayEquals(floatArrayOf(0f, 1f, 0f), d, 1e-5f)
    }

    @Test fun lensFillsWholeScreenWithoutBlack() {
        val out = FloatArray(2)
        for (mm in listOf(32, 42, 60)) for (strength in listOf(0f, 1f, 1.6f)) {
            val lens = LensGeometry(0.1543f, 0.0694f, 0.063f, mm / 1000f, strength)
            for (j in 0..32) {
                var last = -1f
                for (i in 0..32) {
                    lens.leftEyeUv(i / 32f, j / 32f, out)
                    assertTrue(out[0] in 0f..1f && out[1] in 0f..1f)
                    assertTrue(out[0] >= last) // image must not fold over
                    last = out[0]
                }
            }
        }
    }

    @Test fun thermalLevelsHaveHysteresis() {
        assertEquals(Level.COOL, ThermalGuard.classify(0, 38f, Level.COOL))
        assertEquals(Level.WARM, ThermalGuard.classify(0, 39f, Level.COOL))
        assertEquals(Level.WARM, ThermalGuard.classify(0, 38f, Level.WARM))
        assertEquals(Level.COOL, ThermalGuard.classify(0, 37f, Level.WARM))
        assertEquals(Level.HOT, ThermalGuard.classify(3, 30f, Level.COOL))
        assertEquals(Level.CRITICAL, ThermalGuard.classify(0, 47f, Level.HOT))
    }

    @Test fun homeGridIsSymmetricFourByThree() {
        val slots = (0 until Scene.PER_PAGE).map(Scene::slot)
        assertEquals(12, slots.toSet().size)
        assertEquals(4, slots.map { it.first }.distinct().size)
        assertEquals(3, slots.map { it.second }.distinct().size)
        assertEquals(0f, slots.map { it.first }.sum(), 1e-4f)
        for (row in slots.chunked(4)) {
            assertEquals(0f, row.map { it.first }.sum(), 1e-4f)
            for (i in 1 until row.size)
                assertTrue(row[i].first-row[i-1].first >= LauncherGrid.WIDTH)
        }
    }
}
