package dev.kurucan.vision

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.camera.core.CameraInfo
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Rear camera: real-world passthrough and/or hand tracking. Frames are processed in memory only;
 * they are never stored, and the app has no internet permission.
 */
class CameraFeed(
    private val activity: ComponentActivity,
    private val pinch: PinchDetector,
    private val onFrame: () -> Unit,
    private val onError: (String) -> Unit,
) {
    /** While room scanning owns the camera, frames come from outside. */
    private val busy = AtomicBoolean()
    private val worker = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null
    private var passthrough = false
    private var hands = false
    private var analysis: ImageAnalysis? = null
    private var observedCamera: CameraInfo? = null
    private val lenses = CameraLenses(activity)
    private val preferWide = Prefs(activity).wideCamera
    private var selectionReported = false

    val lock = Any()
    /** Read under [lock]. */
    var frame: Bitmap? = null
        private set
    /** Read together with [frame] under [lock]. */
    var lens = CameraProjection.FALLBACK.forImage(4, 3, 0)
        private set

    // Worker thread only.
    private var landmarker: HandLandmarker? = null
    private var small: Bitmap? = null
    private var lastDetect = 0L
    @Volatile private var lastHand = 0L
    private var external: Bitmap? = null
    private var handsFailed = false
    private var statFrames = 0
    private var statHands = 0
    private var statSince = 0L
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    fun configure(passthrough: Boolean, hands: Boolean) {
        if (passthrough == this.passthrough && hands == this.hands) return
        this.passthrough = passthrough
        this.hands = hands
        if (!passthrough && !hands) {
            observedCamera?.cameraState?.removeObservers(activity)
            analysis?.clearAnalyzer()
            provider?.unbindAll()
            worker.execute { pinch.reset() }
            return
        }
        val future = ProcessCameraProvider.getInstance(activity)
        future.addListener({
            try {
                provider = future.get()
                bind()
            } catch (e: Exception) {
                Log.e("Vision", "camera", e)
                onError("Couldn't open the camera")
            }
        }, activity.mainExecutor)
    }

    /** Keep the image upright if the display rotates to landscape later. */
    fun onRotation(rotation: Int) {
        analysis?.targetRotation = rotation
    }

    fun close() {
        observedCamera?.cameraState?.removeObservers(activity)
        provider?.unbindAll()
        worker.execute {
            landmarker?.close()
            landmarker = null
        }
        worker.shutdown()
    }

    private fun bind(useDefault: Boolean = false) {
        val p = provider ?: return
        val passthrough = passthrough
        val hands = hands
        observedCamera?.cameraState?.removeObservers(activity)
        analysis?.clearAnalyzer()
        p.unbindAll()
        if (!passthrough && !hands) return
        val size = if (passthrough) Size(1280, 960) else Size(640, 480)
        val analysis = ImageAnalysis.Builder()
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(size, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                    ).build(),
            )
            .setTargetRotation(activity.display.rotation)
            .build()
        this.analysis = analysis
        val choice = lenses.choose(p, preferWide && !useDefault)
        analysis.setAnalyzer(worker) { image ->
            image.use {
                val projection = choice.projection.forImage(it.width, it.height, it.imageInfo.rotationDegrees)
                store(it, projection)
                if (passthrough) onFrame()
                if (hands && due()) frame?.let { f ->
                    detect(f) { x, y, out, i ->
                        out[i] = (x - projection[2]) / projection[0]
                        out[i + 1] = (projection[3] - y) / projection[1]
                    }
                }
            }
        }
        try {
            val camera = p.bindToLifecycle(activity, choice.selector, analysis)
            observedCamera = camera.cameraInfo
            camera.cameraInfo.cameraState.observe(activity) { state ->
                if (state.error != null && choice.wider && this.analysis === analysis) {
                    Log.w("Vision", "Wider lens failed to open: ${state.error}")
                    // Retry only once, with the default camera; never leave hands without a feed.
                    analysis.clearAnalyzer()
                    runCatching { bind(useDefault = true) }.onFailure {
                        Log.e("Vision", "main camera fallback", it)
                        onError("Couldn't open the camera")
                    }
                    onError("Ultra-wide unavailable; using the main camera")
                }
            }
            if (preferWide && !selectionReported) {
                selectionReported = true
                onError(if (choice.wider) "Wider camera selected for hand tracking" else "No wider camera exposed; using the main camera")
            }
        } catch (e: Exception) {
            if (!choice.wider) throw e
            Log.w("Vision", "Wider lens rejected, trying main camera", e)
            analysis.clearAnalyzer()
            bind(useDefault = true)
            onError("Ultra-wide unavailable; using the main camera")
        }
    }

    private fun store(image: ImageProxy, projection: FloatArray) {
        val source = image.toBitmap()
        val rotation = image.imageInfo.rotationDegrees
        val sideways = rotation % 180 != 0
        val w = if (sideways) source.height else source.width
        val h = if (sideways) source.width else source.height
        synchronized(lock) {
            lens = projection
            val target = frame?.takeIf { it.width == w && it.height == h }
                ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { frame = it }
            val m = Matrix().apply {
                postTranslate(-source.width / 2f, -source.height / 2f)
                postRotate(rotation.toFloat())
                postTranslate(w / 2f, h / 2f)
            }
            Canvas(target).drawBitmap(source, m, null)
        }
        source.recycle()
    }

    /** Check often while a hand is visible and rarely once it has been gone a while: no wasted heat with the hand down. */
    private fun due(): Boolean {
        val now = SystemClock.uptimeMillis()
        val idle = now - lastHand
        return now - lastDetect >= if (idle < 1500) 30 else if (idle < 4000) 60 else 140
    }

    private var handPixels: java.nio.ByteBuffer? = null

    /** Whether a new hand image should be requested (rate limit and idle worker). */
    fun wantsHands(): Boolean = due() && !busy.get()

    /** GL thread: buffer to fill if hands should be detected, otherwise null. */
    fun handBuffer(w: Int, h: Int): java.nio.ByteBuffer? {
        if (!due() || !busy.compareAndSet(false, true)) return null
        return handPixels?.takeIf { it.capacity() == w * h * 4 }
            ?: java.nio.ByteBuffer.allocateDirect(w * h * 4).also { handPixels = it }
    }

    /** [lens]: fx, fy, cx, cy relative to the texture (0..1). [flip]: the image was read rotated 180 degrees. */
    fun submitBuffer(w: Int, h: Int, lens: FloatArray, flip: Boolean, filled: Boolean) {
        if (!filled) return busy.set(false)
        val l = lens.copyOf()
        val ok = runCatching {
            worker.execute {
                try {
                    val bitmap = external?.takeIf { it.width == w && it.height == h }
                        ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { external = it }
                    handPixels!!.rewind()
                    bitmap.copyPixelsFromBuffer(handPixels!!)
                    detect(bitmap) { x, y, out, i ->
                        val u = if (flip) 1 - x else x
                        val v = if (flip) 1 - y else y
                        val s = if (flip) -1f else 1f
                        out[i] = s * (u - l[2]) / l[0]
                        out[i + 1] = s * (l[3] - v) / l[1]
                    }
                } catch (e: Exception) {
                    Log.w("Vision", "hand image", e)
                } finally {
                    busy.set(false)
                }
            }
        }.isSuccess
        if (!ok) busy.set(false)
    }

    fun handsStopped() {
        runCatching { worker.execute { pinch.reset() } }
    }

    private fun detect(source: Bitmap, project: (Float, Float, FloatArray, Int) -> Unit) {
        val now = SystemClock.uptimeMillis()
        lastDetect = now
        if (handsFailed) return
        // An already small image is passed as is, keeping its aspect ratio.
        val scale = minOf(1f, DETECT_W.toFloat() / maxOf(source.width, source.height))
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        val target = if (scale == 1f) source else
            (small?.takeIf { it.width == width && it.height == height }
                ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { small = it }).also {
                Canvas(it).drawBitmap(source, null, Rect(0, 0, width, height), paint)
            }
        try {
            val detector = landmarker ?: create().also { landmarker = it }
            handle(detector.detectForVideo(BitmapImageBuilder(target).build(), now), project)
        } catch (e: Exception) {
            Log.e("Vision", "hand tracking", e)
            handsFailed = true
            onError("Couldn't start hand tracking")
        }
    }

    private var lastPalm = 0f

    private fun handle(result: HandLandmarkerResult, project: (Float, Float, FloatArray, Int) -> Unit) {
        statFrames++
        val hand = result.landmarks().firstOrNull()
        val world = result.worldLandmarks().firstOrNull()
        if (hand == null || world == null) {
            stats(null)
            return pinch.lost()
        }
        statHands++
        fun distance(a: Int, b: Int) = sqrt(
            (world[a].x() - world[b].x()).let { it * it } + (world[a].y() - world[b].y()).let { it * it } +
                (world[a].z() - world[b].z()).let { it * it },
        )
        val gap = distance(4, 8) / distance(0, 9).coerceAtLeast(0.01f)
        lastHand = SystemClock.uptimeMillis()
        val tips = FloatArray(10)
        for ((i, joint) in TIPS.withIndex()) project(hand[joint].x(), hand[joint].y(), tips, i * 2)
        // Distance = real size / angular size; several palm edges together so it stays stable as the hand turns.
        var real = 0f
        var seen = 0f
        val a = FloatArray(2)
        val b = FloatArray(2)
        for ((p, q) in PALM) {
            real += hypot(world[p].x() - world[q].x(), world[p].y() - world[q].y())
            project(hand[p].x(), hand[p].y(), a, 0)
            project(hand[q].x(), hand[q].y(), b, 0)
            seen += hypot(a[0] - b[0], a[1] - b[1])
        }
        // Palm facing: winding of wrist, index and pinky knuckles (clockwise) + which hand it is.
        // MediaPipe assumes a mirrored image; with the rear camera the right hand is reported as "Left".
        val w0 = FloatArray(2); project(hand[0].x(), hand[0].y(), w0, 0)
        project(hand[5].x(), hand[5].y(), a, 0)
        project(hand[17].x(), hand[17].y(), b, 0)
        val ax = a[0] - w0[0]; val ay = a[1] - w0[1]; val bx = b[0] - w0[0]; val by = b[1] - w0[1]
        val turn = (ax * by - ay * bx) / (hypot(ax, ay) * hypot(bx, by)).coerceAtLeast(1e-5f)
        val label = result.handedness().firstOrNull()?.firstOrNull()?.categoryName()
        val palm = when (label) { "Left" -> turn; "Right" -> -turn; else -> 0f }
        lastPalm = palm
        stats(gap)
        pinch.update(tips, gap, real / seen.coerceAtLeast(0.01f), palm)
    }

    /** Only numbers are logged, for tuning; images are never stored. */
    private fun stats(gap: Float?) {
        val now = SystemClock.uptimeMillis()
        if (now - statSince < 1000) return
        Log.i("Vision", "hand: frames=$statFrames seen=$statHands gap=${gap?.let { "%.2f".format(it) } ?: "-"} palm=${"%.2f".format(lastPalm)}")
        statSince = now
        statFrames = 0
        statHands = 0
    }

    private fun create(): HandLandmarker {
        fun build(delegate: Delegate) = HandLandmarker.createFromOptions(
            activity.applicationContext,
            HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task").setDelegate(delegate).build())
                .setRunningMode(RunningMode.VIDEO)
                .setNumHands(1)
                .setMinHandDetectionConfidence(0.4f)
                // Confidence drops when fingers touch; don't drop the hand right away.
                .setMinHandPresenceConfidence(0.35f)
                .setMinTrackingConfidence(0.35f)
                .build(),
        )
        return try {
            build(Delegate.GPU)
        } catch (e: Exception) {
            Log.w("Vision", "no GPU, falling back to CPU", e)
            build(Delegate.CPU)
        }
    }

    private companion object {
        const val DETECT_W = 640
        val TIPS = intArrayOf(4, 8, 12, 16, 20)
        val PALM = listOf(0 to 5, 0 to 17, 5 to 17, 0 to 9)
    }
}
