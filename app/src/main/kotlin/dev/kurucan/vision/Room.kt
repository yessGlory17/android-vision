package dev.kurucan.vision

import android.content.Context
import android.opengl.Matrix
import android.util.Log
import com.google.ar.core.ArCoreApk
import com.google.ar.core.CameraConfig
import com.google.ar.core.CameraConfigFilter
import com.google.ar.core.Config
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.min

/**
 * Room scanning with ARCore: head position, wall/floor surfaces and the camera image.
 * Scene space is HeadTracker's space (y up); the ARCore world is tied to it by a fixed rotation and translation.
 */
class Room(private val context: Context) {
    /** [matrix]: from surface space (x-z plane, y normal) to the scene. */
    class Wall(val matrix: FloatArray, val polygon: FloatArray, val vertical: Boolean) {
        val inverse = FloatArray(16).also { Matrix.invertM(it, 0, matrix, 0) }
        val buffer: FloatBuffer = Gl.floats(polygon)
    }

    class WallHit(val distance: Float, val normal: FloatArray, val vertical: Boolean)

    private var session: Session? = null
    private var defaultCameraConfig: CameraConfig? = null
    var widerCamera = false
        private set
    @Volatile private var running = false
    val active get() = running

    var tracked = false
        private set
    /** Smoothed head position in the scene (meters). */
    val position = FloatArray(3)
    var walls: List<Wall> = emptyList()
        private set
    /** 0..1: scanned surface area and directions looked at. */
    val progress get() = 0.5f * min(1f, area / 5f) + 0.5f * min(1f, Integer.bitCount(sectors) / 8f)
    private var area = 0f
    private var sectors = 0

    // Latest camera frame
    var texture = 0
        private set
    val cameraRotation = FloatArray(16)
    /** fx, fy, cx, cy: divided by the texture size. */
    val lens = FloatArray(4)
    private var frame: Frame? = null

    private var geometry = Triple(-1, 0, 0)
    private var stamp = 0L
    private var lagChecks = 0
    private var clockMatches = 0
    /** Latency of the latest frame (ms). */
    var lag = 0L
        private set
    /** Frame is fresh and tracking healthy: can be painted into the room and used for yaw correction. */
    var fresh = false
        private set
    /** When the last new camera frame arrived (uptime ms). */
    private var lastFrameAt = 0L
    /** When the last tracked frame arrived; 0 if never tracked. */
    private var lastTrackedAt = 0L
    /** A new camera frame arrived in this update (even without tracking): hand tracking uses this. */
    var newFrame = false
        private set

    /**
     * Stall duration (ms). Two cases: ARCore delivers no new frames, or it delivers frames but has lost tracking
     * for more than 3 seconds (when the CPU can't keep up, ARCore's internal state overflows and doesn't recover on its own).
     */
    val stalledFor: Long
        get() {
            if (!running) return 0L
            val now = android.os.SystemClock.uptimeMillis()
            val noFrames = now - lastFrameAt
            val lost = if (lastTrackedAt == 0L) 0L else now - lastTrackedAt - 1500L
            return maxOf(noFrames, lost)
        }
    private var frames = 0
    private var aligned = false
    private var yawDiff = 0f
    private val sceneFromAr = FloatArray(16)
    private val target = FloatArray(3)
    private val pose = FloatArray(16)
    private val scenePose = FloatArray(16)

    /** Called in the background; false if unsupported. */
    fun open(preferWide: Boolean = true): Boolean = try {
        if (ArCoreApk.getInstance().checkAvailability(context) != ArCoreApk.Availability.SUPPORTED_INSTALLED) {
            Log.w(TAG, "ARCore unavailable: ${ArCoreApk.getInstance().checkAvailability(context)}")
            false
        } else {
            val s = Session(context)
            try {
                val defaultCamera = s.cameraConfig
                defaultCameraConfig = defaultCamera
                val configs = s.getSupportedCameraConfigs(CameraConfigFilter(s).setFacingDirection(CameraConfig.FacingDirection.BACK))
                val lenses = CameraLenses(context)
                val mainCoverage = lenses.projection(s.cameraConfig.cameraId)?.coverage
                val widest = if (preferWide && mainCoverage != null) configs.maxByOrNull {
                    lenses.projection(it.cameraId)?.coverage ?: mainCoverage
                }?.takeIf { (lenses.projection(it.cameraId)?.coverage ?: 0f) > mainCoverage * 1.05f } else null
                val candidates = if (widest != null) configs.filter { it.cameraId == widest.cameraId } else
                    configs.filter { it.cameraId == s.cameraConfig.cameraId }
                // Resolution and aspect ratio choose the stream; only the camera ID chooses a different lens.
                Log.i(TAG, "configs: " + configs.joinToString { "id=${it.cameraId} ${it.textureSize}/${it.imageSize}/${it.fpsRange}" })
                candidates.minWithOrNull(
                    compareBy<CameraConfig>({ abs(it.textureSize.width * 3 - it.textureSize.height * 4) > 8 }, { it.textureSize.height < 1000 }, { abs(it.imageSize.height - 480) })
                        .thenByDescending { it.textureSize.width },
                )?.let {
                    try {
                        s.cameraConfig = it
                        widerCamera = widest != null
                    } catch (e: Exception) {
                        if (widest == null) throw e
                        Log.w(TAG, "ARCore wider lens rejected, using main camera", e)
                        s.cameraConfig = defaultCamera
                        widerCamera = false
                    }
                    val selected = s.cameraConfig
                    Log.i(TAG, "camera: id=${selected.cameraId} wider=$widerCamera texture=${selected.textureSize} image=${selected.imageSize}")
                }
                val trackingConfig = Config(s).apply {
                    updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
                    planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
                    lightEstimationMode = Config.LightEstimationMode.DISABLED
                    focusMode = Config.FocusMode.AUTO
                }
                try {
                    s.configure(trackingConfig)
                } catch (e: Exception) {
                    if (!widerCamera) throw e
                    Log.w(TAG, "ARCore wider lens configuration failed, using main camera", e)
                    s.cameraConfig = defaultCamera
                    widerCamera = false
                    s.configure(trackingConfig)
                }
                session = s
                true
            } catch (e: Exception) {
                s.close()
                throw e
            }
        }
    } catch (e: Throwable) {
        Log.e(TAG, "could not open ARCore", e)
        false
    }

    fun resume(): Boolean {
        val s = session ?: return false
        if (running) return true
        return try {
            try {
                s.resume()
            } catch (e: Exception) {
                val fallback = defaultCameraConfig
                if (!widerCamera || fallback == null) throw e
                Log.w(TAG, "ARCore wider lens could not start, using main camera", e)
                s.cameraConfig = fallback
                widerCamera = false
                s.configure(s.config)
                s.resume()
            }
            running = true
            lastFrameAt = android.os.SystemClock.uptimeMillis()
            // After a restart, allow some time to regain tracking.
            if (lastTrackedAt != 0L) lastTrackedAt = lastFrameAt + 2000L
            true
        } catch (e: Exception) {
            Log.e(TAG, "could not start ARCore", e)
            false
        }
    }

    /** Called after rendering has stopped. */
    fun pause() {
        if (!running) return
        running = false
        tracked = false
        frame = null
        session?.pause()
    }

    fun close() {
        pause()
        session?.close()
        session = null
    }

    fun rescan() {
        area = 0f
        sectors = 0
    }

    private var findingPlanes = true

    /**
     * Plane finding is ARCore's most CPU-hungry task. It is turned off after scanning: found walls remain,
     * tracking continues, the phone runs cooler and ARCore is less likely to fall behind and stall.
     */
    fun findPlanes(on: Boolean) {
        val s = session ?: return
        if (on == findingPlanes) return
        try {
            s.configure(s.config.apply {
                planeFindingMode = if (on) Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL else Config.PlaneFindingMode.DISABLED
            })
            findingPlanes = on
            Log.i(TAG, "plane finding ${if (on) "on" else "off"}")
        } catch (e: Exception) {
            Log.w(TAG, "plane finding config", e)
        }
    }

    /** GL thread. true if a new camera frame arrived. */
    fun update(head: HeadTracker, headM: FloatArray, dt: Float, rotation: Int, width: Int, height: Int): Boolean {
        newFrame = false
        val s = session
        if (!running || s == null) return false
        // Frames arrive at 30/s; smoothing only hides the steps, so windows don't "swim" behind head motion.
        val k = 1f - exp(-dt * 30f)
        for (i in 0..2) position[i] += (target[i] - position[i]) * k
        val f = try {
            if (texture == 0) texture = Gl.externalTexture()
            s.setCameraTextureName(texture)
            val now = Triple(rotation, width, height)
            if (geometry != now) {
                s.setDisplayGeometry(rotation, width, height)
                geometry = now
            }
            s.update()
        } catch (e: Exception) {
            Log.w(TAG, "frame", e)
            return false
        }
        if (f.timestamp == 0L || f.timestamp == stamp) return false
        stamp = f.timestamp
        newFrame = true
        // How old is the frame? On a hot phone ARCore falls behind; an old frame gets painted in the wrong place (double image).
        val lagMs = (android.os.SystemClock.elapsedRealtimeNanos() - f.timestamp) / 1_000_000
        if (lagChecks < 30) {
            lagChecks++
            if (lagMs in 0..300) clockMatches++
        }
        val clockOk = clockMatches >= 20 // the measurement is only meaningful if the camera clock matches the system clock
        lag = if (clockOk) lagMs else 0
        fresh = !clockOk || lagMs < 150
        if (!clockOk || lagMs < 600) lastFrameAt = android.os.SystemClock.uptimeMillis()
        frame = f
        val camera = f.camera
        tracked = camera.trackingState == TrackingState.TRACKING
        fresh = fresh && camera.trackingFailureReason == com.google.ar.core.TrackingFailureReason.NONE
        if (!tracked) return false
        if (!clockOk || lagMs < 600) lastTrackedAt = android.os.SystemClock.uptimeMillis()

        camera.displayOrientedPose.toMatrix(pose, 0)
        val arYaw = yaw(pose)
        val headYaw = yaw(headM)
        if (!aligned) {
            yawDiff = headYaw - arYaw
            Matrix.setRotateM(sceneFromAr, 0, (yawDiff * 180.0 / PI).toFloat(), 0f, 1f, 0f)
            Matrix.translateM(sceneFromAr, 0, -pose[12], -pose[13], -pose[14])
            aligned = true
        } else if (fresh && head.turnRate < 0.3f) {
            // The gyro drifts slowly; correct it toward ARCore so windows stay fixed in the room.
            head.correctYaw(wrap(arYaw + yawDiff - headYaw) * 0.04f)
        }
        Matrix.multiplyMM(scenePose, 0, sceneFromAr, 0, pose, 0)
        for (i in 0..2) target[i] = scenePose[12 + i]
        sectors = sectors or (1 shl (((headYaw / (2 * PI) + 1.0) % 1.0) * 12).toInt().coerceIn(0, 11))

        camera.pose.toMatrix(pose, 0)
        Matrix.multiplyMM(cameraRotation, 0, sceneFromAr, 0, pose, 0)
        for (i in 12..14) cameraRotation[i] = 0f
        val intrinsics = camera.textureIntrinsics
        val size = intrinsics.imageDimensions
        lens[0] = intrinsics.focalLength[0] / size[0]
        lens[1] = intrinsics.focalLength[1] / size[1]
        lens[2] = intrinsics.principalPoint[0] / size[0]
        lens[3] = intrinsics.principalPoint[1] / size[1]

        // While plane finding is off, the last found walls stay as they are.
        if (frames++ % 15 == 0 && findingPlanes) collect(s)
        return true
    }

    private fun collect(s: Session) {
        var sum = 0f
        val list = ArrayList<Wall>()
        for (plane in s.getAllTrackables(Plane::class.java)) {
            if (plane.trackingState != TrackingState.TRACKING || plane.subsumedBy != null) continue
            val points = plane.polygon.let { b -> FloatArray(b.remaining()).also(b::get) }
            if (points.size < 6) continue
            val m = FloatArray(16)
            val local = FloatArray(16)
            plane.centerPose.toMatrix(local, 0)
            Matrix.multiplyMM(m, 0, sceneFromAr, 0, local, 0)
            sum += Geometry.area(points)
            list += Wall(m, points, plane.type == Plane.Type.VERTICAL)
        }
        walls = list
        area = maxOf(area, sum)
        if (frames % 150 == 1) Log.i(TAG, "room: planes=${list.size} area=${"%.1f".format(sum)} sectors=${Integer.bitCount(sectors)} lag=${lag}ms")
    }

    /** Nearest scanned surface hit by the ray. */
    fun hit(origin: FloatArray, dir: FloatArray): WallHit? {
        var best: WallHit? = null
        for (w in walls) {
            val m = w.inverse
            val oy = m[1] * origin[0] + m[5] * origin[1] + m[9] * origin[2] + m[13]
            val dy = m[1] * dir[0] + m[5] * dir[1] + m[9] * dir[2]
            if (abs(dy) < 1e-4f) continue
            val t = -oy / dy
            if (t < 0.4f || t >= (best?.distance ?: MAX_DISTANCE)) continue
            val x = m[0] * (origin[0] + dir[0] * t) + m[4] * (origin[1] + dir[1] * t) + m[8] * (origin[2] + dir[2] * t) + m[12]
            val z = m[2] * (origin[0] + dir[0] * t) + m[6] * (origin[1] + dir[1] * t) + m[10] * (origin[2] + dir[2] * t) + m[14]
            if (!Geometry.inside(w.polygon, x, z)) continue
            val side = if (dy > 0) -1f else 1f // normal faces the viewer
            best = WallHit(t, floatArrayOf(w.matrix[4] * side, w.matrix[5] * side, w.matrix[6] * side), w.vertical)
        }
        return best
    }

    companion object {
        private const val TAG = "Vision"
        const val MAX_DISTANCE = 12f
        private fun yaw(m: FloatArray) = atan2(m[8], m[10])
        private fun wrap(a: Float) = atan2(kotlin.math.sin(a), kotlin.math.cos(a))
    }
}

/** Polygon math; points are x0,z0,x1,z1… */
object Geometry {
    fun area(p: FloatArray): Float {
        var s = 0f
        var j = p.size - 2
        for (i in p.indices step 2) {
            s += p[j] * p[i + 1] - p[i] * p[j + 1]
            j = i
        }
        return abs(s) / 2f
    }

    fun inside(p: FloatArray, x: Float, y: Float): Boolean {
        var inside = false
        var j = p.size - 2
        for (i in p.indices step 2) {
            if ((p[i + 1] > y) != (p[j + 1] > y) && x < (p[j] - p[i]) * (y - p[i + 1]) / (p[j + 1] - p[i + 1]) + p[i]) inside = !inside
            j = i
        }
        return inside
    }
}
