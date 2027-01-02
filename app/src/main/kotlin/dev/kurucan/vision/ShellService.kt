package dev.kurucan.vision

import android.annotation.SuppressLint
import android.content.AttributionSource
import android.content.Context
import android.content.ContextWrapper
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.IBinder
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Run by Shizuku in a separate process with the shell (adb) identity.
 *
 * It does only three things: creates virtual displays, launches apps on them, and sends touch/key input to them.
 * It contains no commands for uninstalling packages, clearing data or changing settings. When the main process
 * dies, Shizuku kills this process too, and the system cleans up the virtual displays on its own.
 */
@SuppressLint("PrivateApi", "DiscouragedPrivateApi", "BlockedPrivateApi")
class ShellService(base: Context) : IShellService.Stub() {

    private val context = ShellContext(base)
    private val displays = ConcurrentHashMap<Int, VirtualDisplay>()

    private val inputManager = service("input", "android.hardware.input.IInputManager")
    private val inject = inputManager.javaClass.getMethod(
        "injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType,
    )
    private val setDisplayId = InputEvent::class.java.getMethod("setDisplayId", Int::class.javaPrimitiveType)

    override fun destroy() {
        displays.values.forEach { it.release() }
        exitProcess(0)
    }

    override fun createDisplay(name: String, width: Int, height: Int, dpi: Int, surface: Surface?): Int {
        return createOwnedDisplay(name, width, height, dpi, surface, DISPLAY_FLAGS)
    }

    override fun createDesktopDisplay(surface: Surface?): Int {
        require(DesktopProfile.supported(android.os.Build.VERSION.SDK_INT)) { "Requer Android 16+" }
        return createOwnedDisplay("Minerva Desktop", DesktopProfile.WIDTH, DesktopProfile.HEIGHT, DesktopProfile.DPI, surface,
            DesktopProfile.flags(android.os.Build.VERSION.SDK_INT))
    }

    private fun createOwnedDisplay(name: String, width: Int, height: Int, dpi: Int, surface: Surface?, flags: Int): Int {
        val manager = DisplayManager::class.java.getDeclaredConstructor(Context::class.java)
            .apply { isAccessible = true }
            .newInstance(context)
        val display = if (android.os.Build.VERSION.SDK_INT >= 34) {
            // Apps in windows render at 30 fps: enough for video and reading, at half the heat.
            // The headset view itself still renders at 60 Hz, so head motion stays smooth.
            val config = android.hardware.display.VirtualDisplayConfig.Builder(name, width, height, dpi)
                .setFlags(flags)
                .setSurface(surface)
                .setRequestedRefreshRate(APP_FPS)
                .build()
            runCatching { manager.createVirtualDisplay(config, null, null) }.getOrNull()
                ?: manager.createVirtualDisplay(name, width, height, dpi, surface, flags)
        } else manager.createVirtualDisplay(name, width, height, dpi, surface, flags)
        display ?: error("createVirtualDisplay returned null")
        val id = display!!.display.displayId
        displays[id] = display
        useLocalKeyboard(id)
        return id
    }

    override fun desktopTasks(displayId: Int): String {
        if (!displays.containsKey(displayId)) return "Display encerrado"
        return runCatching {
            val atm = Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null)!!
            val tasks = atm.javaClass.getMethod("getAllRootTaskInfosOnDisplay", Int::class.javaPrimitiveType)
                .invoke(atm, displayId) as List<*>
            val field = Class.forName("android.app.TaskInfo").getField("topActivity")
            val packages = tasks.mapNotNull { task -> (field.get(task) as? android.content.ComponentName)?.packageName }
                .distinct().take(4)
            if (packages.isEmpty()) "Sem atividade detectada" else packages.joinToString(", ").take(180)
        }.getOrDefault("Diagnóstico indisponível nesta ROM")
    }

    override fun resizeDisplay(displayId: Int, width: Int, height: Int, dpi: Int) {
        displays[displayId]?.resize(width, height, dpi)
    }

    override fun setSurface(displayId: Int, surface: Surface?) {
        displays[displayId]?.surface = surface
    }

    override fun releaseDisplay(displayId: Int) {
        displays.remove(displayId)?.release()
    }

    override fun launch(displayId: Int, component: String): String? {
        if (!displays.containsKey(displayId)) return "Display closed"
        // Only a plain "package/activity" name is accepted, so nothing can be smuggled in as an extra `am` option.
        if (!COMPONENT.matches(component)) return "Invalid component"
        // Arguments are passed as an array; no shell interpretation.
        return runLaunch(listOf("am", "start", "--display", displayId.toString(),
            "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER",
            "-f", "0x10000000", "-n", component))
    }

    override fun launchChat(displayId: Int, packageName: String): String? {
        if (!displays.containsKey(displayId)) return "Display closed"
        if (!ChatBrowser.allowed(packageName)) return "Browser not supported"
        return runLaunch(listOf("am", "start", "--display", displayId.toString(),
            "-a", "android.intent.action.VIEW", "-d", ChatBrowser.URL,
            "-f", "0x10000000", "-p", packageName))
    }

    override fun launchSearch(displayId:Int,packageName:String,query:String):String?{
        if(!displays.containsKey(displayId))return "Display closed"
        if(!ChatBrowser.allowed(packageName))return "Browser not supported"
        val url=V9WebSearch.url(query)?:return "Invalid query"
        return runLaunch(listOf("am","start","--display",displayId.toString(),"-a","android.intent.action.VIEW","-d",url,"-f","0x10000000","-p",packageName))
    }

    private fun runLaunch(args: List<String>): String? {
        val process = ProcessBuilder(args).redirectErrorStream(true).start()
        // Drain the pipe concurrently so readText cannot defeat the launch timeout.
        val output = StringBuffer()
        val reader = Thread {
            runCatching {
                process.inputStream.bufferedReader().use { input ->
                    val chunk = CharArray(1024)
                    while (true) {
                        val n = input.read(chunk)
                        if (n < 0) break
                        val keep = minOf(n, 16384 - output.length)
                        if (keep > 0) output.append(chunk, 0, keep)
                    }
                }
            }
        }.apply { isDaemon = true; name = "MinervaLaunchDrain"; start() }
        try {
            if (!process.waitFor(10, TimeUnit.SECONDS)) return "Timed out"
            reader.join(500)
            val error = output.toString().lineSequence().firstOrNull { it.startsWith("Error") || "Exception" in it }
            return error ?: if (process.exitValue() != 0) "Launch failed" else null
        } finally {
            if (process.isAlive) process.destroyForcibly()
            runCatching { process.inputStream.close() }
        }
    }

    override fun hasContent(displayId: Int): Int = if (!displays.containsKey(displayId)) -1 else try {
        val atm = Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null)!!
        val tasks = atm.javaClass
            .getMethod("getAllRootTaskInfosOnDisplay", Int::class.javaPrimitiveType)
            .invoke(atm, displayId) as List<*>
        val used = tasks.any { task ->
            Class.forName("android.app.TaskInfo").getField("topActivity").get(task) != null
        }
        if (used) 1 else 0
    } catch (e: Exception) {
        Log.w(TAG, "hasContent", e)
        -1
    }

    override fun touch(displayId: Int, action: Int, x: Float, y: Float, downTime: Long) {
        val props = MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_FINGER
        }
        val coords = MotionEvent.PointerCoords().apply {
            this.x = x
            this.y = y
            pressure = if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) 0f else 1f
            size = 1f
        }
        val event = MotionEvent.obtain(
            downTime, SystemClock.uptimeMillis(), action, 1, arrayOf(props), arrayOf(coords),
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
        send(event, displayId)
        event.recycle()
    }

    override fun mouse(displayId: Int, action: Int, x: Float, y: Float, buttons: Int, changed: Int, downTime: Long) {
        if (!displays.containsKey(displayId) || !x.isFinite() || !y.isFinite()) return
        val props = MotionEvent.PointerProperties().apply { id=0; toolType=MotionEvent.TOOL_TYPE_MOUSE }
        val coords = MotionEvent.PointerCoords().apply { this.x=x; this.y=y; pressure=if(buttons==0) 0f else 1f }
        val event = MotionEvent.obtain(downTime,SystemClock.uptimeMillis(),action,1,arrayOf(props),arrayOf(coords),
            0,buttons,1f,1f,0,0,InputDevice.SOURCE_MOUSE,0)
        try {
            if (changed != 0) {
                val set = MotionEvent::class.java.getMethod("setActionButton",Int::class.javaPrimitiveType)
                set.invoke(event,changed)
            }
            send(event,displayId)
        } catch(e:Exception) { Log.w(TAG,"mouse button",e) }
        finally { event.recycle() }
    }

    override fun scroll(displayId: Int, x: Float, y: Float, h: Float, v: Float) {
        val now = SystemClock.uptimeMillis()
        val props = MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_MOUSE
        }
        val coords = MotionEvent.PointerCoords().apply {
            this.x = x
            this.y = y
            setAxisValue(MotionEvent.AXIS_HSCROLL, h)
            setAxisValue(MotionEvent.AXIS_VSCROLL, v)
        }
        val event = MotionEvent.obtain(
            now, now, MotionEvent.ACTION_SCROLL, 1, arrayOf(props), arrayOf(coords),
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0,
        )
        send(event, displayId)
        event.recycle()
    }

    override fun key(displayId: Int, action: Int, keyCode: Int, metaState: Int) {
        val now = SystemClock.uptimeMillis()
        send(
            KeyEvent(
                now, now, action, keyCode, 0, metaState,
                KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD,
            ),
            displayId,
        )
    }

    private fun send(event: InputEvent, displayId: Int) {
        // Never inject input into the main display: only into displays we created.
        if (!displays.containsKey(displayId)) return
        try {
            setDisplayId.invoke(event, displayId)
            inject.invoke(inputManager, event, 0 /* INJECT_INPUT_EVENT_MODE_ASYNC */)
        } catch (e: Exception) {
            Log.w(TAG, "inject", e.cause ?: e)
        }
    }

    /** Show the keyboard in the app's own window, not on the phone's main display. */
    private fun useLocalKeyboard(displayId: Int) {
        try {
            val wm = service("window", "android.view.IWindowManager")
            wm.javaClass
                .getMethod("setDisplayImePolicy", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
                .invoke(wm, displayId, 0 /* DISPLAY_IME_POLICY_LOCAL */)
        } catch (e: Exception) {
            Log.w(TAG, "ime", e.cause ?: e)
        }
    }

    private fun service(name: String, type: String): Any {
        val binder = Class.forName("android.os.ServiceManager")
            .getMethod("getService", String::class.java).invoke(null, name) as IBinder
        return Class.forName("$type\$Stub")
            .getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
    }

    /** System services require the package name to match the calling uid; for shell that is com.android.shell. */
    private class ShellContext(base: Context) : ContextWrapper(base) {
        override fun getPackageName() = SHELL
        override fun getOpPackageName() = SHELL
        override fun getApplicationContext(): Context = this
        override fun getAttributionSource(): AttributionSource =
            AttributionSource.Builder(Process.myUid()).setPackageName(SHELL).build()
    }

    private companion object {
        const val TAG = "VisionShell"
        const val SHELL = "com.android.shell"
        const val APP_FPS = 30f
        val COMPONENT = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+/[A-Za-z0-9_.$]+")

        const val DISPLAY_FLAGS =
            (1 shl 0) or // PUBLIC
                (1 shl 1) or // PRESENTATION
                (1 shl 3) or // OWN_CONTENT_ONLY
                (1 shl 6) or // SUPPORTS_TOUCH
                (1 shl 8) or // DESTROY_CONTENT_ON_REMOVAL: apps must not jump to the main display on exit
                (1 shl 10) or // TRUSTED
                (1 shl 13) or // TOUCH_FEEDBACK_DISABLED
                (1 shl 14) // OWN_FOCUS (Android 14+)
    }
}
