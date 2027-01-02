package dev.kurucan.vision

import android.graphics.Bitmap
import android.opengl.GLES30.*
import android.opengl.GLUtils
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos

/** Background: procedural environments or the real world from the camera. Used only on the GL thread. */
class Environment(private val drawQuad: () -> Unit) {
    private val generator = Program(Shaders.SCREEN_V, Shaders.ENV_F)
    private val sky = Program(Shaders.SCREEN_V, Shaders.SKY_F)
    private var pano: Target? = null
    private var cameraTex = 0
    private var cameraSize = 0 to 0

    private var shown = -1
    private var wanted = 0
    private var tile = -1
    var fade = 0f
        private set
    /** Environment ready in pano; -1: none or incomplete. */
    private var panoKind = -1
    private var genKind = -1
    /** How much of the real world turns into the virtual environment (0..1); starts in front and spreads around. */
    var immersion = 0f
    var immersionKind = 0
    private var immersionNow = 0f
    private val immersionCenter = floatArrayOf(0f, 0f, -1f)
    /** Cinema: the surroundings dim (0..1). */
    var dim = 0f
    private var dimNow = 0f
    var atmosphere=V9Atmosphere.DAY
    private val atmosphereNow=floatArrayOf(1f,1f,1f,1f)
    private var skyBlendNow=0f
    private var skyWarmthNow=0f
    var rain=0f
    private var rainNow=0f
    private var rainTime=0f
    var brightness = 1f
    private var brightnessNow = 1f
    private val blendPainter = runCatching { Program(Shaders.SCREEN_V, Shaders.BLEND_F) }.getOrNull()
    private val shade get() = fade * (1f - 0.8f * dimNow) * (if (shown == CAMERA) 1f else brightnessNow)
    val light get() = shade

    /** The blend opens around [yaw] (degrees), the gaze direction. */
    fun immersionToward(yaw: Float) {
        Panel.direction(yaw, 0f, immersionCenter)
    }

    /** null if the driver doesn't support it: continue without the room view. */
    private val roomPainter = runCatching { Program(Shaders.SCREEN_V, Shaders.ROOM_F) }
        .onFailure { android.util.Log.e("Vision", "room painter", it) }.getOrNull()
    private val livePainter = runCatching { Program(Shaders.LIVE_V, Shaders.LIVE_F) }
        .onFailure { android.util.Log.e("Vision", "live painter", it) }.getOrNull()
    private var liveTexture = 0
    private var roomPano: Target? = null
    private var roomFrames = 0
    private var paintTick = 0
    private var genTick = 0
    private val live = FloatArray(16)
    private val lens = FloatArray(4)

    /** The real world is shown (live camera or scanned room). */
    val realWorld get() = shown == CAMERA
    /** Without room scanning, the camera image is head-locked. */
    val isCamera get() = shown == CAMERA && roomPano == null
    val texture get() = if (shown == CAMERA) roomPano?.tex ?: cameraTex else pano?.tex ?: 0

    fun select(kind: Int) {
        wanted = WorldCatalog.normalize(kind)
    }

    fun thumbnail(kind: Int): Int {
        val t = Target(384, 240, mipmaps = true)
        t.bind()
        generator.use()
        glUniform1i(generator["uKind"], kind)
        glUniform1i(generator["uThumb"], 1)
        glDisable(GL_BLEND)
        drawQuad()
        Gl.bind(0, t.tex)
        glGenerateMipmap(GL_TEXTURE_2D)
        val tex = t.tex
        t.releaseFramebuffer()
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        return tex
    }

    /** Spreads heavy generation across frames: doesn't stall or overheat the GPU. */
    fun update(dt: Float) {
        // Never leave the old panorama fully black while waiting for a camera frame.
        if (wanted == CAMERA && cameraTex == 0 && roomPano == null && shown != CAMERA) {
            if (shown < 0 && generate(WorldCatalog.BEACH)) shown = WorldCatalog.BEACH
            fade = (fade + dt * 1.2f).coerceAtMost(1f)
            return
        }
        if (shown != wanted) {
            fade = (fade - dt * 3f).coerceAtLeast(0f)
            if (fade > 0f) return
            if (wanted == CAMERA) {
                if (cameraTex == 0 && roomPano == null) return // waiting for the first frame
                shown = CAMERA
                return
            }
            if (generate(wanted)) shown = wanted
        } else {
            fade = (fade + dt * 1.2f).coerceAtMost(1f)
        }
        // While in the real world, the virtual environment is prepared piece by piece in the background for blending.
        if (shown == CAMERA && immersion > 0f && genTick++ % 2 == 0) generate(immersionKind)
        val ready = shown == CAMERA && panoKind == immersionKind && blendPainter != null
        immersionNow += ((if (ready) immersion else 0f) - immersionNow) * (1f - kotlin.math.exp(-dt * 2.2f))
        if (immersionNow < 0.002f && immersion == 0f) immersionNow = 0f
        dimNow += (dim - dimNow) * (1f - kotlin.math.exp(-dt * 3f))
        brightnessNow += (brightness.coerceIn(0.4f, 1f) - brightnessNow) * (1f - kotlin.math.exp(-dt * 3f))
        val target=if(shown==WorldCatalog.BEACH)atmosphere else V9Atmosphere.DAY
        val blend=(1f-kotlin.math.exp(-dt*1.6f)).coerceIn(0f,1f)
        atmosphereNow[0]+=(target.red-atmosphereNow[0])*blend
        atmosphereNow[1]+=(target.green-atmosphereNow[1])*blend
        atmosphereNow[2]+=(target.blue-atmosphereNow[2])*blend
        atmosphereNow[3]+=(target.shade-atmosphereNow[3])*blend
        skyBlendNow+=(target.skyBlend-skyBlendNow)*blend
        skyWarmthNow+=(target.skyWarmth-skyWarmthNow)*blend
        val rainTarget=if(shown==WorldCatalog.BEACH)rain.coerceIn(0f,1f) else 0f
        rainNow+=(rainTarget-rainNow)*blend
        if(rainTarget==0f&&rainNow<.005f)rainNow=0f
        if(rainNow>.005f)rainTime=(rainTime+dt.coerceIn(0f,.1f))%256f
    }

    /** Generates one tile of the environment; true when all are done. */
    private fun generate(kind: Int): Boolean {
        if (panoKind == kind) return true
        if (genKind != kind) {
            genKind = kind
            panoKind = -1
            tile = -1
        }
        val target = pano ?: Target(PANO_W, PANO_H, mipmaps = true, repeat = true).also { pano = it }
        tile++
        target.bind()
        glEnable(GL_SCISSOR_TEST)
        glScissor(tile % COLS * TILE, tile / COLS * TILE, TILE, TILE)
        generator.use()
        glUniform1i(generator["uKind"], kind)
        glUniform1i(generator["uThumb"], 0)
        glDisable(GL_BLEND)
        drawQuad()
        glDisable(GL_SCISSOR_TEST)
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        glEnable(GL_BLEND)
        if (tile < COLS * ROWS - 1) return false
        Gl.bind(0, target.tex)
        glGenerateMipmap(GL_TEXTURE_2D)
        panoKind = kind
        tile = -1
        return true
    }

    /** Room scanning was disabled; the camera image is head-locked again. */
    fun dropRoom() {
        roomPano?.release()
        roomPano = null
    }

    /** Paints what the camera sees into the surroundings; every place looked at stays in place at full resolution. */
    fun paintRoom(room: Room, motion: Float) {
        // The room view isn't visible in a virtual environment; don't waste heat.
        if (shown != CAMERA && wanted != CAMERA) return
        val roomPainter = checkNotNull(roomPainter) { "no room painter" }
        val target = roomPano ?: Target(PANO_W, PANO_H, mipmaps = true, repeat = true).also {
            roomPano = it
            it.bind()
            glClearColor(0f, 0f, 0f, 0f) // alpha 0: not seen yet
            glClear(GL_COLOR_BUFFER_BIT)
        }
        room.cameraRotation.copyInto(live)
        room.lens.copyInto(lens)
        liveTexture = room.texture
        // Frames in motion are blurry and leave gray streaks: only paint while the head moves slowly.
        // The surroundings update every other frame: invisible to the eye, halves the GPU load.
        if (motion > 0.25f || paintTick++ % 2 != 0) {
            glBindFramebuffer(GL_FRAMEBUFFER, 0)
            return
        }
        target.bind()
        roomPainter.use()
        Gl.bind(0, room.texture, android.opengl.GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
        glUniform1i(roomPainter["uTex"], 0)
        glUniformMatrix4fv(roomPainter["uLive"], 1, false, live, 0)
        glUniform4fv(roomPainter["uLens"], 1, lens, 0)
        glEnable(GL_BLEND)
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        glEnable(GL_SCISSOR_TEST)
        // Only the slice the camera sees is painted.
        val pitch = asin((-live[9]).coerceIn(-1f, 1f))
        val yaw = atan2(-live[8], live[10])
        val half = 0.80f
        val y0 = (((pitch - half) / PI + 0.5) * PANO_H).toInt().coerceIn(0, PANO_H)
        val y1 = (((pitch + half) / PI + 0.5) * PANO_H).toInt().coerceIn(0, PANO_H)
        if (abs(pitch) > 0.6f) {
            glScissor(0, y0, PANO_W, y1 - y0)
            drawQuad()
        } else {
            val w = (half / cos(pitch + if (pitch > 0) 0.5f else -0.5f) / PI * PANO_W).toInt().coerceAtMost(PANO_W)
            val x0 = ((yaw / (2 * PI) + 0.5) * PANO_W).toInt() - w / 2
            for (shift in intArrayOf(-PANO_W, 0, PANO_W)) {
                val a = (x0 + shift).coerceIn(0, PANO_W)
                val c = (x0 + shift + w).coerceIn(0, PANO_W)
                if (c <= a) continue
                glScissor(a, y0, c - a, y1 - y0)
                drawQuad()
            }
        }
        glDisable(GL_SCISSOR_TEST)
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        if (shown == CAMERA && roomFrames++ % 120 == 0) { // for glass blur and filling gaps
            Gl.bind(0, target.tex)
            glGenerateMipmap(GL_TEXTURE_2D)
        }
    }

    private val handPainter = runCatching { Program(Shaders.SCREEN_V, Shaders.HAND_F) }.getOrNull()
    private var handTarget: Target? = null

    private val pbo = IntArray(2)
    private val fences = LongArray(2)
    private var pboNext = 0
    private var pboSize = 0

    /**
     * Downscales the camera frame to [w]x[h] and starts an asynchronous readback. A synchronous read waits for the GPU
     * and stalls rendering every time, so the result is collected on a later frame with [takeHands].
     */
    fun startHands(room: Room, w: Int, h: Int, flip: Boolean) {
        val painter = handPainter ?: return
        if (fences[pboNext] != 0L) return // previous readback not collected yet
        val target = handTarget?.takeIf { it.width == w && it.height == h } ?: Target(w, h).also { handTarget?.release(); handTarget = it }
        if (pbo[0] == 0 || pboSize != w * h * 4) {
            if (pbo[0] != 0) glDeleteBuffers(2, pbo, 0)
            glGenBuffers(2, pbo, 0)
            pboSize = w * h * 4
            for (id in pbo) {
                glBindBuffer(GL_PIXEL_PACK_BUFFER, id)
                glBufferData(GL_PIXEL_PACK_BUFFER, pboSize, null, GL_STREAM_READ)
            }
        }
        target.bind()
        glDisable(GL_BLEND)
        painter.use()
        Gl.bind(0, room.texture, android.opengl.GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
        glUniform1i(painter["uTex"], 0)
        glUniform1i(painter["uFlip"], if (flip) 1 else 0)
        drawQuad()
        glBindBuffer(GL_PIXEL_PACK_BUFFER, pbo[pboNext])
        glReadPixels(0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, 0)
        glBindBuffer(GL_PIXEL_PACK_BUFFER, 0)
        fences[pboNext] = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0)
        pboNext = 1 - pboNext
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        glEnable(GL_BLEND)
    }

    /** Fills [out] if a readback has finished. Never waits. */
    fun takeHands(out: () -> java.nio.ByteBuffer?): Boolean {
        for (k in 0..1) {
            val i = (pboNext + k) % 2 // oldest first
            val f = fences[i]
            if (f == 0L) continue
            val state = glClientWaitSync(f, 0, 0)
            if (state != GL_ALREADY_SIGNALED && state != GL_CONDITION_SATISFIED) continue
            glDeleteSync(f)
            fences[i] = 0L
            val buffer = out() ?: return false
            glBindBuffer(GL_PIXEL_PACK_BUFFER, pbo[i])
            val mapped = glMapBufferRange(GL_PIXEL_PACK_BUFFER, 0, pboSize, GL_MAP_READ_BIT) as? java.nio.ByteBuffer
            val ok = mapped != null
            if (mapped != null) {
                buffer.clear()
                buffer.put(mapped)
                buffer.flip()
            }
            glUnmapBuffer(GL_PIXEL_PACK_BUFFER)
            glBindBuffer(GL_PIXEL_PACK_BUFFER, 0)
            return ok
        }
        return false
    }

    fun uploadCamera(bitmap: Bitmap) {
        val size = bitmap.width to bitmap.height
        if (cameraTex == 0 || size != cameraSize) {
            if (cameraTex != 0) Gl.delete(cameraTex)
            cameraTex = Gl.texture(bitmap)
            cameraSize = size
        } else {
            Gl.bind(0, cameraTex)
            GLUtils.texSubImage2D(GL_TEXTURE_2D, 0, 0, 0, bitmap)
            glGenerateMipmap(GL_TEXTURE_2D)
        }
    }

    /** [tan]: tangents of the left, bottom, right and top view angles. */
    fun draw(head: FloatArray, tan: FloatArray, viewProj: FloatArray, eye: FloatArray) {
        glDisable(GL_BLEND)
        sky.use()
        Gl.bind(0, texture)
        glUniform1i(sky["uEnv"], 0)
        glUniformMatrix4fv(sky["uHead"], 1, false, head, 0)
        glUniform4fv(sky["uTan"], 1, tan, 0)
        glUniform1f(sky["uFade"], shade)
        val saturation=when(shown) { WorldCatalog.BEACH -> VisualHarmony.BEACH_SATURATION; WorldCatalog.CINEMA -> VisualHarmony.CINEMA_SATURATION; else -> 1f }
        val highlight=when(shown) { WorldCatalog.BEACH -> VisualHarmony.BEACH_HIGHLIGHT; WorldCatalog.CINEMA -> VisualHarmony.CINEMA_HIGHLIGHT; else -> 0f }
        glUniform2f(sky["uHarmony"],saturation,highlight)
        if(shown==WorldCatalog.BEACH)glUniform4fv(sky["uAtmosphere"],1,atmosphereNow,0) else glUniform4f(sky["uAtmosphere"],1f,1f,1f,1f)
        glUniform2f(sky["uSkyMood"],if(shown==WorldCatalog.BEACH)skyBlendNow else 0f,skyWarmthNow)
        glUniform2f(sky["uRain"],if(shown==WorldCatalog.BEACH)rainNow else 0f,rainTime)
        glUniform1i(sky["uCamera"], if (isCamera) 1 else if (realWorld) 2 else 0)
        glUniform2f(sky["uCamTan"], CAM_TAN_X, CAM_TAN_Y)
        drawQuad()
        glEnable(GL_BLEND)
        if (shown != CAMERA) return
        if (roomPano != null && livePainter != null) drawLive(viewProj, eye)
        val painter = blendPainter
        if (immersionNow > 0.003f && painter != null && panoKind == immersionKind) {
            glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
            painter.use()
            Gl.bind(0, pano!!.tex)
            glUniform1i(painter["uEnv"], 0)
            glUniformMatrix4fv(painter["uHead"], 1, false, head, 0)
            glUniform4fv(painter["uTan"], 1, tan, 0)
            glUniform1f(painter["uFade"], shade)
            glUniform1f(painter["uAmount"], immersionNow)
            glUniform3fv(painter["uCenter"], 1, immersionCenter, 0)
            drawQuad()
        }
    }

    private fun drawLive(viewProj: FloatArray, eye: FloatArray) {
        val livePainter = livePainter ?: return
        glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        livePainter.use()
        Gl.bind(0, liveTexture, android.opengl.GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
        glUniform1i(livePainter["uTex"], 0)
        glUniformMatrix4fv(livePainter["uViewProj"], 1, false, viewProj, 0)
        glUniform3fv(livePainter["uEye"], 1, eye, 0)
        glUniformMatrix4fv(livePainter["uLive"], 1, false, live, 0)
        glUniform4fv(livePainter["uLens"], 1, lens, 0)
        glUniform1f(livePainter["uFade"], shade)
        drawQuad()
    }

    companion object {
        const val CAMERA = 3
        const val STUDIO = 4
        const val THEATER = 5
        /** Poco F5 main camera: 6.49 x 4.87 mm sensor, 4.68 mm focal length. */
        const val CAM_TAN_X = 0.694f
        const val CAM_TAN_Y = 0.521f
        private const val PANO_W = 4096
        private const val PANO_H = 2048
        private const val TILE = 512
        private const val COLS = PANO_W / TILE
        private const val ROWS = PANO_H / TILE
    }
}
