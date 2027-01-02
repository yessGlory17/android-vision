package dev.kurucan.vision

import android.graphics.SurfaceTexture
import android.os.SystemClock
import android.view.MotionEvent
import android.view.Surface
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.hypot

/** A virtual display plus its 3D window. Texture work happens on the GL thread. */
class AppWindow(val app: AppEntry, startWide: Boolean, private val shell: ShellClient, val desktop: Boolean = false, val chatWeb: Boolean = false) {
    val panel = Panel(dist = 2f, free = true)
    val tex = Gl.externalTexture()
    val texMatrix = FloatArray(16)
    private val texture = SurfaceTexture(tex)
    val surface = Surface(texture)
    private val frameReady = AtomicBoolean()
    private var lastAcquireAt = -1L
    private var sampleAt = -1L
    private var acquiredCount = 0
    var sampledUpdates = 0; private set
    var acquisitionInterval = 0L; private set

    @Volatile var displayId = -1
    @Volatile var closed = false
    val launchedAt = SystemClock.uptimeMillis()
    @Volatile var hadContent = false
    @Volatile var launchReady = false
    @Volatile var readyAt = 0L
    val health = WindowHealth() // IO executor only
    @Volatile var desktopTasks = "Aguardando display"
    val acceptsInput get() = !closed && launchReady && displayId >= 0 && hasFrame && (desktop || hadContent)
    private var touchActive = false
    private var nativeMouse = false
    private var nativeButton = 1
    private var hoverX = 0f; private var hoverY = 0f
    private var hovering = false
    private var hoverAt = 0L
    @Volatile var hasFrame = false
        private set
    var size = if (desktop) 0.72f else 1f
    val density get() = if (desktop) DesktopProfile.DPI else DPI
    var monitorSlot = 0
    var movedByUser = false
    var minimized = false
    /** Distance when placed (meters). */
    var distance = 2f
    private var lastFlip = 0L

    /** Pixel size of the virtual display; freely resizable from the corner. */
    @Volatile var pixelW = if (desktop) DesktopProfile.WIDTH else if (startWide) LONG else SHORT
        private set
    @Volatile var pixelH = if (desktop) DesktopProfile.HEIGHT else if (startWide) SHORT else LONG
        private set
    val wide get() = pixelW > pixelH
    /** Size shown while dragging the corner, until released (meters). */
    var preview: FloatArray? = null
    val width get() = preview?.get(0) ?: (pixelW * METERS_PER_PX * size)
    val height get() = preview?.get(1) ?: (pixelH * METERS_PER_PX * size)

    /** Converts the requested size in meters to pixels; the app re-lays out for the new size. */
    fun resizeTo(widthM: Float, heightM: Float) {
        if (desktop) {
            // Scale the virtual screen without changing its pixel resolution or aspect.
            size = (widthM / (pixelW * METERS_PER_PX)).coerceIn(0.5f,2.5f)
            return
        }
        setPixelSize(pixelsFor(widthM),pixelsFor(heightM))
    }

    /** Restore exact saved pixel sizes without converting through physical meters. */
    fun setPixelSize(width:Int,height:Int) {
        if(desktop) return
        val w=(width.coerceIn(MIN_PX,MAX_PX)/2)*2
        val h=(height.coerceIn(MIN_PX,MAX_PX)/2)*2
        if(w==pixelW && h==pixelH) return
        pixelW=w; pixelH=h
        texture.setDefaultBufferSize(pixelW,pixelH)
        if(displayId>=0) shell.call { it.resizeDisplay(displayId,pixelW,pixelH,DPI) }
    }

    /** Closest size within limits (meters). */
    fun clampMeters(m: Float) = pixelsFor(m) * METERS_PER_PX * size

    private fun pixelsFor(m: Float) = ((m / (METERS_PER_PX * size)).toInt().coerceIn(MIN_PX, MAX_PX) / 2) * 2

    private var downTime = 0L
    private var startX = 0f
    private var startY = 0f
    private var dragging = false
    private var deadZone = 26f

    init {
        texture.setDefaultBufferSize(pixelW, pixelH)
        texture.setOnFrameAvailableListener { frameReady.set(true) }
    }

    fun updateTexture(now:Long, interval:Long) {
        acquisitionInterval=interval
        if(sampleAt<0L) sampleAt=now
        if(now-sampleAt>=2000L) {
            sampledUpdates=(acquiredCount*1000L/(now-sampleAt)).toInt()
            acquiredCount=0; sampleAt=now
        }
        // Leave the pending flag set during throttling; consume the freshest available frame.
        // Always acquire the first frame, and keep draining even hidden displays.
        if(hasFrame && lastAcquireAt>=0L && now-lastAcquireAt<interval) return
        if(frameReady.getAndSet(false)) {
            texture.updateTexImage()
            texture.getTransformMatrix(texMatrix)
            lastAcquireAt=now; acquiredCount++
            hasFrame=true
            if(desktop) hadContent=true
        }
    }

    /** The window follows the app's requested orientation; rate-limited so it doesn't flip back and forth. */
    fun flip(force: Boolean): Boolean {
        if (desktop) return false
        val now = SystemClock.uptimeMillis()
        if (!force && now - lastFlip < 1200) return false
        lastFlip = now
        pixelW = pixelH.also { pixelH = pixelW }
        texture.setDefaultBufferSize(pixelW, pixelH)
        if (displayId >= 0) shell.call { it.resizeDisplay(displayId, pixelW, pixelH, DPI) }
        return true
    }

    /** u,v: 0..1 inside the window, from the top-left corner. */
    fun touchDown(u: Float, v: Float, hand: Boolean, mouse: Boolean = false) {
        if (!acceptsInput) return
        if (touchActive) touchCancel()
        touchActive = true
        nativeMouse = mouse && desktop
        nativeButton = 1
        deadZone = if (mouse) 0f else if (hand) 44f else 26f
        downTime = SystemClock.uptimeMillis()
        startX = u * pixelW
        startY = v * pixelH
        dragging = false
        if (nativeMouse) {
            mouseHoverExit()
            native(MotionEvent.ACTION_HOVER_MOVE,startX,startY,0,0,downTime)
            native(MotionEvent.ACTION_DOWN, startX,startY,1,0)
            native(MotionEvent.ACTION_BUTTON_PRESS,startX,startY,1,1)
        } else send(MotionEvent.ACTION_DOWN, startX, startY)
    }

    fun touchMove(u: Float, v: Float) {
        if (!touchActive) return
        val x = u * pixelW
        val y = v * pixelH
        // Natural head jitter must not turn a tap into a scroll.
        if (!dragging) {
            if (hypot(x - startX, y - startY) <= deadZone) return
            dragging = true
        } else if (hypot(x-lastX,y-lastY)<.25f) return
        if (nativeMouse) native(MotionEvent.ACTION_MOVE,x,y,nativeButton,0) else send(MotionEvent.ACTION_MOVE, x, y)
        lastX = x
        lastY = y
    }

    private var lastX = 0f
    private var lastY = 0f

    fun touchUp() = finishTouch(MotionEvent.ACTION_UP)
    fun touchCancel() = finishTouch(MotionEvent.ACTION_CANCEL)
    private fun finishTouch(action: Int) {
        if (!touchActive) return
        touchActive = false
        val x = if (dragging) lastX else startX; val y = if (dragging) lastY else startY
        if (nativeMouse) {
            if (action != MotionEvent.ACTION_CANCEL) native(MotionEvent.ACTION_BUTTON_RELEASE,x,y,0,nativeButton)
            native(action,x,y,0,0)
            nativeMouse = false
        } else send(action,x,y)
    }

    fun mouseHover(u: Float, v: Float) {
        if (!desktop || !acceptsInput || touchActive) return
        val x = (u*pixelW).coerceIn(0f,pixelW-1f)
        val y = (v*pixelH).coerceIn(0f,pixelH-1f)
        val now = SystemClock.uptimeMillis()
        if (!hovering) { hovering = true; hoverAt = now; native(MotionEvent.ACTION_HOVER_ENTER,x,y,0,0,now) }
        else if (now - hoverAt < 16 || (hypot(x-hoverX,y-hoverY)<0.7f)) return
        hoverAt=now; hoverX=x; hoverY=y
        native(MotionEvent.ACTION_HOVER_MOVE,x,y,0,0,now)
    }
    fun mouseHoverExit() {
        if (!hovering) return
        hovering=false
        native(MotionEvent.ACTION_HOVER_EXIT,hoverX,hoverY,0,0,SystemClock.uptimeMillis())
    }
    fun beginContextMouse(u: Float,v: Float) {
        if (!desktop || !acceptsInput) return
        touchCancel(); mouseHoverExit()
        touchActive=true; nativeMouse=true; nativeButton=2; dragging=false
        downTime=SystemClock.uptimeMillis(); startX=u*pixelW; startY=v*pixelH
        native(MotionEvent.ACTION_DOWN,startX,startY,2,0)
        native(MotionEvent.ACTION_BUTTON_PRESS,startX,startY,2,2)
    }
    fun endContextMouse() { if (nativeMouse && nativeButton==2) touchUp() }
    private fun native(action:Int,x:Float,y:Float,buttons:Int,changed:Int,time:Long=downTime) {
        if (displayId<0 || closed) return
        shell.call { it.mouse(displayId,action,x.coerceIn(0f,pixelW-1f),y.coerceIn(0f,pixelH-1f),buttons,changed,time) }
    }
    private fun send(action: Int, x: Float, y: Float) {
        if (displayId < 0 || closed) return
        shell.call { it.touch(displayId, action, x.coerceIn(0f, pixelW - 1f), y.coerceIn(0f, pixelH - 1f), downTime) }
    }

    fun scroll(u: Float, v: Float, h: Float, amount: Float) {
        if (!acceptsInput) return
        shell.call { it.scroll(displayId, u * pixelW, v * pixelH, h, amount) }
    }

    fun releaseTexture() {
        surface.release()
        texture.release()
        Gl.delete(tex)
    }

    companion object {
        const val LONG = 1200
        const val SHORT = 720
        const val DPI = 270
        const val METERS_PER_PX = 0.00132f
        const val MIN_PX = 400
        const val MAX_PX = 2000
    }
}
