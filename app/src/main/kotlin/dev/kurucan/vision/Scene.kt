package dev.kurucan.vision

import android.content.Context
import android.opengl.GLES11Ext
import android.opengl.GLES30.*
import android.opengl.Matrix
import android.os.SystemClock
import android.view.KeyEvent
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/** The whole UI: home view, app windows, pointer. Runs only on the GL thread. */
class Scene(
    context: Context,
    private val prefs: Prefs,
    private val shell: ShellClient,
    private val thermal: ThermalGuard,
    private val room: Room,
    private val host: Host,
) {
    interface Host {
        /** Creates the virtual display and launches the app in the background. */
        fun openWindow(window: AppWindow)
        fun closeWindow(window: AppWindow)
        fun launchOnPhone(component: String)
        fun settingsChanged()
        fun recenter()
        fun rescan()
        /** Retries if the shell service hasn't started. */
        fun reconnect()
        fun volume(step: Int): String
        fun exit()
        fun requestVoice()
        fun toggleWake()
        fun replayAssistant()
        fun silenceAssistant()
    }

    private enum class Tab { APPS, ENVIRONMENTS, SETTINGS, ASSISTANT }

    private val quad = Program(Shaders.QUAD_V, Shaders.quadF(false))
    private val quadExternal = Program(Shaders.QUAD_V, Shaders.quadF(true))
    private val unit = Gl.buffer(floatArrayOf(-.5f, -.5f, .5f, -.5f, -.5f, .5f, .5f, .5f))
    val environment = Environment(::drawUnit)
    private val text = TextPainter(context)

    private val home = Panel(dist = 2f)
    private val tabs = Panel(yaw = 29f, dist = 2f)
    private val status = Panel(pitch = 19.5f, dist = 2f)
    private val dock = Panel(pitch = -31f, dist = 1.65f)
    private var dockDirty = true
    private var dockQuick = false
    private val toast = Panel(pitch = -17f, dist = 1.5f)
    private val scan = Panel(pitch = -11f, dist = 1.6f)
    /** Small menu that opens above the hand when the palm faces the user. */
    private val wrist = Panel(dist = 1.2f)
    private var wristUntil = 0L
    private var palmSince = 0L
    /** Window in cinema mode and its previous placement (position, yaw, pitch, scale, distance, moved by user). */
    private var cinema: AppWindow? = null
    private var cinemaBack = FloatArray(8)
    /** Share of the real world turned into the virtual environment (percent). */
    private var immersion = 0
    private var scanning = false
    private var scanShown = -1
    private var toastText = ""
    private val wallProgram = Program(Shaders.WALL_V, Shaders.WALL_F)
    private var wallAlpha = 0f
    private var toastUntil = 0L
    private var apps: List<AppEntry> = emptyList()
    private var tab = Tab.APPS
    private var assistantText = "Diga: pergunte à IA, seguido da sua pergunta."
    private var assistantPage = 0
    private var assistantQuestion = ""
    private var page = 0
    private var pageAnim = 0f
    private var pageCount = 1
    private var statusText = ""
    private var voiceStatus = ""
    private var wakeArmed = false
    private val thumbnails = IntArray(3)

    private val windows = ArrayList<AppWindow>()
    private var focused: AppWindow? = null
    private var homeVisible = true
    private var waiting: AppEntry? = null

    // Pointer
    private class Hit(val panel: Panel, val element: Element?, val x: Float, val y: Float, val t: Float)

    private val ray = floatArrayOf(0f, 0f, -1f)
    private var pointerActive = true
    private var hit: Hit? = null
    private var pressed: Hit? = null
    private var isDown = false
    private var downAt = 0L
    private var longFired = false
    private var swiped = false
    private var grabYaw = 0f
    private var grabPitch = 0f
    private var grabDistance = 2f
    private var pressYaw = 0f
    private var pressPitch = 0f
    /** Head position in the room. */
    private val eye = FloatArray(3)
    // Hand: the target arrives from the camera at ~30/s; the pointer eases toward it every frame.
    private var handSeen = false
    private var handFresh = false
    private var handPressed = false
    private var closeness = 0f
    private val tipTarget = FloatArray(10)
    private val tips = FloatArray(10)
    private val handNow = FloatArray(2)
    private val handPressAt = FloatArray(2)
    /** Where the user aimed before the fingers started closing; the click goes there. */
    private val aimAt = FloatArray(2)
    private var aimTime = 0L
    private val handShift = FloatArray(2)
    private var handDepth = 0f
    private var depthAtPress = 0f
    private val headNow = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    private var headGaze = false
    private var gazeStart: FloatArray? = null
    private var dwell = 0f
    private var dwellElement: Element? = null
    private val dwellRay = FloatArray(3)
    private var dwellSpent = false

    private val tmp = FloatArray(3)
    private val model = FloatArray(16)
    private val headInv = FloatArray(16)
    private val identity = FloatArray(16).also { Matrix.setIdentityM(it, 0) }

    init {
        for (i in thumbnails.indices) thumbnails[i] = environment.thumbnail(i)
        environment.select(prefs.environment)
        buildTabs()
        buildHome()
    }

    // ---------------------------------------------------------------- UI construction

    fun setApps(list: List<AppEntry>) {
        apps = list
        dockDirty = true
        buildHome()
    }

    private fun label(panel: Panel, value: String, x: Float, y: Float, em: Float, weight: Int = 500, maxEm: Float = 40f, align: Float = 0f, alpha: Float = 1f): Element {
        val t = text.text(value, weight, maxEm)
        val h = em * t.height / TextPainter.PX
        val w = h * t.width / t.height
        return panel.add(Element(x - align * w / 2f, y, w, h, Shaders.IMAGE).apply {
            tex = t.id
            color = floatArrayOf(1f, 1f, 1f, alpha)
        })
    }

    private fun button(panel: Panel, glyph: Glyph, x: Float, y: Float, size: Float, selected: Boolean = false, glass: Boolean = false, action: () -> Unit) {
        val base = if (glass) Element(x, y, size, size, Shaders.GLASS).apply { color = floatArrayOf(0f, 0f, 0f, 0f) }
        else Element(x, y, size, size, Shaders.SOLID).apply { color = floatArrayOf(0.25f, 0.75f, 0.95f, if (selected) 0.38f else 0f) }
        base.radius = size / 2
        base.onClick = action
        panel.add(base)
        panel.add(Element(x, y, size * 0.5f, size * 0.5f, Shaders.IMAGE).apply { tex = text.glyph(glyph).id; z = 0.008f })
    }

    private fun buildTabs(): Unit = tabs.rebuild {
        tabs.add(Element(0f, 0f, 0.19f, 1.23f, Shaders.GLASS).apply { radius = 0.095f; color = floatArrayOf(0f, 0f, 0f, 0f) })
        button(tabs, Glyph.APPS, 0f, 0.51f, 0.15f, tab == Tab.APPS) { show(Tab.APPS) }
        button(tabs, Glyph.ENVIRONMENT, 0f, 0.34f, 0.15f, tab == Tab.ENVIRONMENTS) { show(Tab.ENVIRONMENTS) }
        button(tabs, Glyph.SETTINGS, 0f, 0.17f, 0.15f, tab == Tab.SETTINGS) { show(Tab.SETTINGS) }
        button(tabs, Glyph.ASSISTANT, 0f, 0f, 0.15f, tab == Tab.ASSISTANT) { show(Tab.ASSISTANT) }
        button(tabs, Glyph.MIC, 0f, -0.17f, 0.15f) { host.requestVoice() }
        button(tabs, Glyph.WAKE, 0f, -0.34f, 0.15f, wakeArmed) { host.toggleWake() }
        button(tabs, Glyph.EXIT, 0f, -0.51f, 0.15f) { host.exit() }
    }

    private fun show(next: Tab) {
        tab = next
        buildTabs()
        home.elements.clear()
        home.alpha = 0f
        buildHome()
    }

    fun voiceCommand(raw: String) {
        if (scanning) { toast("Conclua o mapeamento primeiro"); return }
        val command = VoiceCommand.parse(raw)
        fun withWindow(action: (AppWindow) -> Unit) {
            val win = focused
            if (win == null || win.closed) toast("Abra um aplicativo primeiro")
            else { setHome(false); action(win) }
        }
        fun selectEnvironment(id: Int) {
            prefs.environment = id
            environment.select(id)
            if (id != Environment.CAMERA) { immersion = 0; environment.immersion = 0f }
            host.settingsChanged()
            if (homeVisible) buildHome()
            toast("Ambiente alterado")
        }
        when (command.kind) {
            VoiceCommand.Kind.OPEN -> {
                val name = VoiceCommand.appName(command.argument)
                val exact = apps.filter { VoiceCommand.normalize(it.label) == name }
                val candidates = if (exact.isNotEmpty()) exact else apps.filter { VoiceCommand.normalize(it.label).startsWith(name) }
                if (candidates.size == 1) open(candidates.first())
                else toast(if (candidates.isEmpty()) "Aplicativo não encontrado: $name" else "Mais de um aplicativo. Diga o nome completo.")
            }
            VoiceCommand.Kind.HOME -> { setHome(true); show(Tab.APPS) }
            VoiceCommand.Kind.SETTINGS -> { setHome(true); show(Tab.SETTINGS) }
            VoiceCommand.Kind.ENVIRONMENTS -> { setHome(true); show(Tab.ENVIRONMENTS) }
            VoiceCommand.Kind.GATHER -> if (windows.isEmpty()) toast("Nenhuma janela aberta") else gather()
            VoiceCommand.Kind.RECENTER -> host.recenter()
            VoiceCommand.Kind.BACK -> if (focused != null && !homeVisible) onBack() else { setHome(true); show(Tab.APPS) }
            VoiceCommand.Kind.CINEMA -> withWindow { toggleCinema(it) }
            VoiceCommand.Kind.CINEMA_ON -> withWindow { if (cinema !== it) toggleCinema(it) }
            VoiceCommand.Kind.CINEMA_OFF -> { exitCinema(true); toast("Modo cinema desativado") }
            VoiceCommand.Kind.VOLUME_UP -> toast("Volume: " + host.volume(1))
            VoiceCommand.Kind.VOLUME_DOWN -> toast("Volume: " + host.volume(-1))
            VoiceCommand.Kind.NEXT -> if (tab == Tab.APPS && homeVisible) goTo(page + 1) else toast("Abra o launcher primeiro")
            VoiceCommand.Kind.PREVIOUS -> if (tab == Tab.APPS && homeVisible) goTo(page - 1) else toast("Abra o launcher primeiro")
            VoiceCommand.Kind.BIGGER -> withWindow { exitCinema(true); resize(it, 0.12f); toast("Janela ampliada") }
            VoiceCommand.Kind.SMALLER -> withWindow { exitCinema(true); resize(it, -0.12f); toast("Janela reduzida") }
            VoiceCommand.Kind.NEARER -> withWindow { exitCinema(true); push(it, 1 / 1.4f) }
            VoiceCommand.Kind.FARTHER -> withWindow { exitCinema(true); push(it, 1.4f) }
            VoiceCommand.Kind.ENVIRONMENT -> {
                val id = listOf("lago", "lua", "dunas", "mundo real").indexOf(command.argument)
                if (id in 0..3) selectEnvironment(id) else toast("Ambiente não reconhecido")
            }
            VoiceCommand.Kind.HELP -> toast("Diga: abrir Chrome, aumentar janela, reunir ou ajustes")
            VoiceCommand.Kind.UNKNOWN -> toast("Comando não reconhecido. Diga: ajuda")
        }
    }

    /** Dock lives on its own panel so apps remain visible while using quick controls. */
    private fun buildDock(): Unit = dock.rebuild {
        val running = windows.map { it.app.component }
        val items = DesktopDock.select(apps.map { it.component }, running)
            .mapNotNull { component -> apps.firstOrNull { it.component == component } ?: windows.firstOrNull { it.app.component == component }?.app }
        val step = 0.19f
        val total = items.size + 3
        val w = total * step + 0.08f
        dock.add(Element(0f, 0f, w, 0.23f, Shaders.GLASS).apply {
            radius = 0.09f; color = floatArrayOf(0.015f, 0.05f, 0.08f, 0.42f)
        })
        fun x(i: Int) = (i - (total - 1) / 2f) * step
        button(dock, Glyph.APPS, x(0), 0.025f, 0.14f, glass = true) { setHome(true) }
        label(dock, "Apps", x(0), -0.075f, 0.032f, 600).z = 0.008f
        items.forEachIndexed { i, app ->
            val px = x(i + 1)
            val win = windows.firstOrNull { it.app.component == app.component }
            if (app.backTex == 0) {
                app.backTex = Gl.texture(app.back)
                app.frontTex = Gl.texture(app.front)
            }
            dock.add(Element(px, 0.027f, 0.152f, 0.152f, Shaders.SOLID).apply {
                radius = 0.042f
                color = if (win != null && win === focused) floatArrayOf(0.28f, 0.79f, 1f, 0.7f)
                else floatArrayOf(1f, 1f, 1f, 0.08f)
                onClick = {
                    if (win != null && !win.closed) { focus(win); toast("Foco: " + app.label) }
                    else open(app)
                }
            })
            dock.add(Element(px, 0.027f, 0.118f, 0.118f, Shaders.IMAGE).apply {
                radius = 0.033f; tex = app.backTex; front = app.frontTex; z = 0.006f
            })
            if (win != null) dock.add(Element(px, -0.067f, if (win === focused) 0.048f else 0.024f, 0.011f, Shaders.SOLID).apply {
                radius = 0.0055f; color = floatArrayOf(0.47f, 0.88f, 1f, 1f); z = 0.008f
            })
            else label(dock, app.label, px, -0.078f, 0.029f, 500, 5f).z = 0.008f
        }
        button(dock, Glyph.MIC, x(total - 2), 0.025f, 0.14f, glass = true) { host.requestVoice() }
        label(dock, "Voz", x(total - 2), -0.075f, 0.032f, 600).z = 0.008f
        button(dock, Glyph.SETTINGS, x(total - 1), 0.025f, 0.14f, selected = dockQuick) { dockQuick = !dockQuick; dockDirty = true }
        label(dock, "Atalhos", x(total - 1), -0.075f, 0.032f, 600).z = 0.008f
        if (dockQuick) {
            val actions = listOf(
                Triple(Glyph.ARRANGE, "Reunir") { gather() },
                Triple(Glyph.RECENTER, "Centro") { host.recenter() },
                Triple(Glyph.MINUS, "Vol -") { toast("Volume: " + host.volume(-1)) },
                Triple(Glyph.PLUS, "Vol +") { toast("Volume: " + host.volume(1)) },
                Triple(Glyph.WAKE, "Ei Link") { host.toggleWake() }
            )
            dock.add(Element(0f, -0.25f, 1.02f, 0.23f, Shaders.GLASS).apply {
                radius = 0.07f; color = floatArrayOf(0.015f, 0.05f, 0.08f, 0.42f)
            })
            actions.forEachIndexed { i, item ->
                val px = (i - 2) * 0.19f
                button(dock, item.first, px, -0.225f, 0.13f, selected = item.first == Glyph.WAKE && wakeArmed) { item.third() }
                label(dock, item.second, px, -0.32f, 0.028f, 600).z = 0.008f
            }
        }
    }

    private fun buildHome(): Unit = home.rebuild {
        val title = when (tab) {
            Tab.APPS -> "Aplicativos"
            Tab.ENVIRONMENTS -> "Ambientes"
            Tab.SETTINGS -> "Ajustes"
            Tab.ASSISTANT -> "Link Assistant"
        }
        // Settings already occupy the full vertical panel; keep the header clear of its controls.
        if (tab != Tab.SETTINGS) {
            label(home, "COSMODEX  /  " + title, 0f, 0.57f, 0.046f, 650, 25f, alpha = 0.92f)
        }
        when (tab) {
            Tab.APPS -> buildApps()
            Tab.ENVIRONMENTS -> buildEnvironments()
            Tab.SETTINGS -> buildSettings()
            Tab.ASSISTANT -> buildAssistant()
        }
    }

    fun showAssistant(question: String, answer: String, openPanel: Boolean = true) {
        assistantQuestion = question.take(240)
        assistantText = answer.take(2400)
        assistantPage = 0
        if (openPanel) {
            setHome(true)
            show(Tab.ASSISTANT)
        } else if (homeVisible && tab == Tab.ASSISTANT) buildHome()
        else toast("Resposta disponível no Link Assistant")
    }

    private fun buildAssistant() {
        val lines = AssistantQuestion.wrap(assistantText, 36)
        val pages = lines.chunked(7)
        assistantPage = assistantPage.coerceIn(0, pages.lastIndex)
        home.add(Element(0f, -0.03f, 1.40f, 1.02f, Shaders.GLASS).apply {
            radius = 0.07f; color = floatArrayOf(0.02f, 0.12f, 0.18f, 0.25f)
        })
        label(home, if (assistantQuestion.isBlank()) "Perguntas e respostas" else assistantQuestion, -0.60f, 0.38f, 0.041f, 650, 25f, align = -1f).z = 0.01f
        pages[assistantPage].forEachIndexed { index, line ->
            label(home, line, -0.60f, 0.24f - index * 0.082f, 0.041f, 500, 36f, align = -1f).z = 0.01f
        }
        button(home, Glyph.BACK, -0.47f, -0.43f, 0.115f, glass = true) {
            if (assistantPage > 0) { assistantPage--; buildHome() }
        }
        label(home, "${assistantPage + 1} / ${pages.size}", -0.20f, -0.43f, 0.039f, 600).z = 0.01f
        button(home, Glyph.NEXT, 0.07f, -0.43f, 0.115f, glass = true) {
            if (assistantPage < pages.lastIndex) { assistantPage++; buildHome() }
        }
        button(home, Glyph.SPEAKER, 0.26f, -0.43f, 0.105f, glass = true) { host.replayAssistant() }
        button(home, Glyph.SILENCE, 0.43f, -0.43f, 0.105f, glass = true) { host.silenceAssistant() }
        button(home, Glyph.MIC, 0.60f, -0.43f, 0.105f, glass = true) { host.requestVoice() }
    }

    private fun buildApps() {
        if (apps.isEmpty()) {
            label(home, "Carregando aplicativos…", 0f, 0f, 0.05f)
            return
        }
        val pages = apps.chunked(PER_PAGE)
        pageCount = pages.size
        page = page.coerceIn(0, pageCount - 1)
        pages.forEachIndexed { p, list ->
            list.forEachIndexed { i, app ->
                val (gx, gy) = slot(i)
                if (app.backTex == 0) {
                    app.backTex = Gl.texture(app.back)
                    app.frontTex = Gl.texture(app.front)
                }
                home.add(Element(gx, gy + 0.03f, 0.205f, 0.205f, Shaders.IMAGE).apply {
                    radius = 0.054f
                    tex = app.backTex
                    front = app.frontTex
                    lift = 0.07f
                    hitPad = 0.03f
                    page = p
                    onClick = { open(app) }
                    onLong = { host.launchOnPhone(app.component) }
                })
                label(home, app.label, gx, gy - 0.115f, 0.037f, 550, 7.6f).page = p
            }
        }
        if (pageCount > 1) {
            // Dedicated large page controls supplement the original swipe and initials.
            for ((x, delta) in listOf(-0.89f to -1, 0.89f to 1)) {
                home.add(Element(x, -0.60f, 0.13f, 0.105f, Shaders.SOLID).apply {
                    radius = 0.045f
                    color = floatArrayOf(0.18f, 0.65f, 0.84f, 0.46f)
                    hitPad = 0.015f
                    onClick = { goTo(page + delta) }
                })
                label(home, if (delta < 0) "‹" else "›", x, -0.60f, 0.063f, 650).z = 0.008f
            }
            // Initials instead of page dots: jump straight to a page in a long list.
            val step = minOf(0.105f, 1.5f / pageCount)
            home.add(Element(0f, -0.60f, step * pageCount + 0.05f, 0.105f, Shaders.GLASS).apply { radius = 0.0525f; color = floatArrayOf(0f, 0f, 0f, 0f) })
            pages.forEachIndexed { p, list ->
                val x = (p - (pageCount - 1) / 2f) * step
                home.add(Element(x, -0.60f, step * 0.92f, 0.085f, Shaders.SOLID).apply {
                    radius = 0.0425f
                    color = floatArrayOf(0.25f, 0.75f, 0.95f, if (p == page) 0.5f else 0f)
                    onClick = { goTo(p) }
                })
                label(home, list.first().label.take(1).uppercase(Locale.getDefault()), x, -0.60f, 0.042f, 600).z = 0.005f
            }
        }
    }

    /** Pages wrap around: going back from the first page lands on the last, and forward from the last lands on the first. */
    private fun goTo(target: Int) {
        if (pageCount <= 1) return
        val next = ((target % pageCount) + pageCount) % pageCount
        if (next == page) return
        // When wrapping, don't slide past every page: the new page enters from one side.
        if (target < 0) pageAnim = next + 1f
        else if (target >= pageCount) pageAnim = next - 1f
        page = next
        buildHome()
    }

    private fun buildEnvironments() {
        val names = listOf("Lago", "Lua", "Dunas", "Mundo real")
        for (i in 0..3) {
            val x = if (i % 2 == 0) -0.33f else 0.33f
            val y = if (i < 2) 0.27f else -0.22f
            val card = if (i < 3) Element(x, y, 0.6f, 0.375f, Shaders.IMAGE).apply { tex = thumbnails[i] }
            else Element(x, y, 0.6f, 0.375f, Shaders.GLASS).apply { color = floatArrayOf(0f, 0f, 0f, 0f) }
            card.radius = 0.06f
            card.lift = 0.05f
            card.onClick = {
                prefs.environment = i
                environment.select(i)
                if (i != Environment.CAMERA) { immersion = 0; environment.immersion = 0f }
                host.settingsChanged()
                buildHome()
            }
            home.add(card)
            val selected = prefs.environment == i
            label(home, if (selected) "● ${names[i]}" else names[i], x, y - 0.125f, 0.045f, 650).apply { z = 0.01f; lift = 0.05f }
        }
        if (prefs.environment != Environment.CAMERA) return
        // Gradually turns the real world into the selected landscape.
        val y = -0.56f
        home.add(Element(0f, y, 1.26f, 0.14f, Shaders.GLASS).apply { radius = 0.07f; color = floatArrayOf(0f, 0f, 0f, 0f) })
        label(home, "Mesclar", -0.57f, y, 0.042f, 600, align = -1f).z = 0.005f
        for ((k, name) in listOf("Lago", "Lua", "Dunas").withIndex()) {
            val x = -0.2f + k * 0.17f
            home.add(Element(x, y, 0.15f, 0.085f, Shaders.SOLID).apply {
                radius = 0.0425f
                color = floatArrayOf(1f, 1f, 1f, if (prefs.blendKind == k) 0.32f else 0.1f)
                hitPad = 0.01f
                onClick = {
                    prefs.blendKind = k
                    environment.immersionKind = k
                    if (immersion == 0) setImmersion(50)
                    buildHome()
                }
            })
            label(home, name, x, y, 0.036f, 600).z = 0.008f
        }
        for ((glyph, x, d) in listOf(Triple(Glyph.MINUS, 0.3f, -25), Triple(Glyph.PLUS, 0.55f, 25))) {
            home.add(Element(x, y, 0.095f, 0.095f, Shaders.SOLID).apply {
                radius = 0.0475f
                color = floatArrayOf(1f, 1f, 1f, 0.14f)
                hitPad = 0.012f
                onClick = { setImmersion(immersion + d); buildHome() }
            })
            home.add(Element(x, y, 0.048f, 0.048f, Shaders.IMAGE).apply { tex = text.glyph(glyph).id; z = 0.008f })
        }
        label(home, "$immersion%", 0.425f, y, 0.04f, 650).z = 0.005f
    }

    /** How much of the real world turns into the landscape; when raised from 0 it starts from the current gaze direction. */
    private fun setImmersion(percent: Int) {
        val next = percent.coerceIn(0, 100)
        if (prefs.environment != Environment.CAMERA) return
        if (immersion == 0 && next > 0) environment.immersionToward(deg(atan2(headNow[8], headNow[10])))
        immersion = next
        environment.immersionKind = prefs.blendKind
        environment.immersion = next / 100f
    }

    private fun buildSettings() {
        val rows = 11
        val rowH = 0.118f
        val w = 1.36f
        home.add(Element(0f, 0f, w, rows * rowH + 0.08f, Shaders.GLASS).apply { radius = 0.09f; color = floatArrayOf(0f, 0f, 0f, 0f) })
        var index = 0
        fun rowY() = ((rows - 1) / 2f - index++) * rowH
        fun changed() {
            host.settingsChanged()
            buildHome()
        }
        fun toggle(title: String, value: Boolean, set: (Boolean) -> Unit) {
            val y = rowY()
            label(home, title, -w / 2 + 0.09f, y, 0.047f, align = -1f).z = 0.005f
            home.add(Element(w / 2 - 0.15f, y, 0.15f, 0.085f, Shaders.SOLID).apply {
                radius = 0.0425f
                color = if (value) floatArrayOf(0.2f, 0.78f, 0.35f, 1f) else floatArrayOf(1f, 1f, 1f, 0.18f)
                hitPad = 0.02f
                onClick = { set(!value); changed() }
            })
            home.add(Element(w / 2 - 0.15f + if (value) 0.0325f else -0.0325f, y, 0.07f, 0.07f, Shaders.SOLID).apply { radius = 0.035f; z = 0.01f })
        }
        fun stepper(title: String, value: String, change: (Int) -> Unit) {
            val y = rowY()
            label(home, title, -w / 2 + 0.09f, y, 0.047f, align = -1f).z = 0.005f
            for ((glyph, x, d) in listOf(Triple(Glyph.MINUS, w / 2 - 0.40f, -1), Triple(Glyph.PLUS, w / 2 - 0.12f, 1))) {
                home.add(Element(x, y, 0.1f, 0.1f, Shaders.SOLID).apply {
                    radius = 0.05f
                    color = floatArrayOf(1f, 1f, 1f, 0.14f)
                    hitPad = 0.012f
                    onClick = { change(d); changed() }
                })
                home.add(Element(x, y, 0.05f, 0.05f, Shaders.IMAGE).apply { tex = text.glyph(glyph).id; z = 0.008f })
            }
            label(home, value, w / 2 - 0.26f, y, 0.042f, 600).z = 0.005f
        }
        toggle("Selecionar pelo olhar", prefs.dwell) { prefs.dwell = it }
        toggle("Gestos com as mãos", prefs.hands) { prefs.hands = it }
        toggle("Cursor pela mão", prefs.handPointer) { prefs.handPointer = it }
        toggle("Modo óculos VR", prefs.stereo) { prefs.stereo = it }
        toggle("Menu pela palma", prefs.wristMenu) { prefs.wristMenu = it }
        toggle("Gravar vídeo (1080p)", prefs.demo) { prefs.demo = it }
        stepper("Volume", host.volume(0)) { host.volume(it) }
        stepper("Distância IPD", "${prefs.ipdMm} mm") { prefs.ipdMm += it }
        stepper("Campo de visão", "${100 * 42 / prefs.lensMm}%") { prefs.lensMm -= it * 2 }
        stepper("Correção da lente", "${prefs.distortion}%") { prefs.distortion += it * 10 }
        val y = rowY()
        home.add(Element(if (room.active) -0.3f else 0f, y, 0.5f, 0.1f, Shaders.SOLID).apply {
            radius = 0.05f
            color = floatArrayOf(1f, 1f, 1f, 0.16f)
            onClick = { host.recenter() }
        })
        label(home, "Centralizar", if (room.active) -0.3f else 0f, y, 0.045f, 600).z = 0.008f
        if (room.active) {
            home.add(Element(0.3f, y, 0.52f, 0.1f, Shaders.SOLID).apply {
                radius = 0.05f
                color = floatArrayOf(1f, 1f, 1f, 0.16f)
                onClick = { host.rescan() }
            })
            label(home, "Mapear novamente", 0.3f, y, 0.042f, 600).z = 0.008f
        }
    }

    fun voiceIndicator(message: String, armed: Boolean) {
        voiceStatus = message
        if (wakeArmed != armed) { wakeArmed = armed; buildTabs(); dockDirty = true }
        statusText = ""
        refreshStatus()
    }

    private fun refreshStatus() {
        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date())
        val hand = if (room.active && !room.tracked) "   ·   Localizando" else if (!prefs.hands) "" else if (handSeen) "   ·   Mão visível" else "   ·   Buscando mão"
        val value = "$time   ·   ${thermal.batteryPercent}%   ·   ${thermal.batteryTemp.toInt()}°C" + hand +
            "|v" + voiceStatus +
            if (windows.isNotEmpty()) "|w" else ""
        if (value == statusText) return
        statusText = value
        status.rebuild {
            val hasWindows = windows.isNotEmpty()
            status.add(Element(0f, if (hasWindows) 0.06f else 0f, if (prefs.hands || room.active) 1.15f else 0.74f, 0.09f, Shaders.GLASS).apply { radius = 0.045f; color = floatArrayOf(0f, 0f, 0f, 0f); blocks = false })
            label(status, value.substringBefore("|v"), 0f, if (hasWindows) 0.06f else 0f, 0.042f, 600).z = 0.005f
            if (voiceStatus.isNotEmpty()) {
                val y = if (hasWindows) -0.175f else -0.115f
                status.add(Element(0f, y, 0.97f, 0.10f, Shaders.SOLID).apply {
                    radius = 0.05f; color = floatArrayOf(0.04f, 0.30f, 0.39f, 0.95f)
                    onClick = { if (wakeArmed) host.toggleWake() else host.requestVoice() }
                })
                label(status, voiceStatus + " · parar", 0f, y, 0.036f, 650, 27f).z = 0.008f
            }
            if (hasWindows) {
                status.add(Element(-0.15f, -0.055f, 0.52f, 0.095f, Shaders.GLASS).apply {
                    radius = 0.0475f
                    color = floatArrayOf(0f, 0f, 0f, 0f)
                    onClick = { setHome(false) }
                })
                label(status, "Janelas (${windows.size})", -0.15f, -0.055f, 0.038f, 600).z = 0.006f
                status.add(Element(0.27f, -0.055f, 0.28f, 0.095f, Shaders.GLASS).apply {
                    radius = 0.0475f
                    color = floatArrayOf(0f, 0f, 0f, 0f)
                    onClick = { gather() }
                })
                label(status, "Reunir", 0.27f, -0.055f, 0.038f, 600).z = 0.006f
            }
        }
    }

    fun toast(message: String) {
        toastText = message
        toast.rebuild {
            val t = text.text(message, 600, 34f)
            val h = 0.04f * t.height / TextPainter.PX
            val w = h * t.width / t.height
            toast.add(Element(0f, 0f, w + 0.12f, 0.11f, Shaders.GLASS).apply { radius = 0.055f; color = floatArrayOf(0f, 0f, 0f, 0.2f); blocks = false })
            label(toast, message, 0f, 0f, 0.04f, 600, 34f).z = 0.006f
        }
        toast.targetYaw = rayYaw()
        toast.yaw = toast.targetYaw
        toast.visible = true
        toastUntil = SystemClock.uptimeMillis() + 4500
    }

    // ---------------------------------------------------------------- windows

    private fun open(app: AppEntry) {
        windows.firstOrNull { it.app.component == app.component }?.let {
            windows.remove(it)
            windows.add(it)
            it.movedByUser = false
            arrange()
            setHome(false)
            return
        }
        if (shell.service == null) {
            if (ShellClient.isReady()) {
                waiting = app
                host.reconnect()
                toast("Connecting for ${app.label}; it will open when ready")
            } else toast("Shizuku inativo. Confira a tela inicial")
            return
        }
        // No window is ever closed automatically, so unsaved work isn't lost.
        if (windows.size >= MAX_WINDOWS) {
            toast("Limite de $MAX_WINDOWS janelas. Feche uma primeiro")
            return
        }
        if (app.backTex == 0) {
            app.backTex = Gl.texture(app.back)
            app.frontTex = Gl.texture(app.front)
        }
        val window = AppWindow(app, app.landscape, shell)
        windows.add(window)
        buildWindow(window)
        arrange()
        window.panel.settle()
        setHome(false)
        host.openWindow(window)
    }

    /** Opens the app that was selected while waiting for the connection. */
    fun onShellReady() {
        val app = waiting ?: return
        waiting = null
        if (!scanning && (homeVisible || windows.isNotEmpty())) open(app)
    }

    /** The newest goes in the middle, the others on either side; windows moved by the user are left alone. */
    private fun arrange() {
        val center = home.yaw
        fun yawOf(w: AppWindow) = deg(atan2(-(w.panel.targetPos[0] - eye[0]), -(w.panel.targetPos[2] - eye[2])))
        val taken = windows.filter { it.movedByUser }.map(::yawOf).toMutableList()
        for (w in windows.asReversed()) {
            if (w.movedByUser) continue
            // Don't open on top of a manually placed window; use the nearest free direction.
            val yaw = center + (floatArrayOf(0f, 45f, -45f, 90f, -90f).firstOrNull { o -> taken.none { abs(angle(it - center - o)) < 38f } } ?: 0f)
            taken += yaw
            place(w, yaw, 0f, 2f)
        }
        focused = windows.lastOrNull()
        dockDirty = true
    }

    private fun buildWindow(win: AppWindow): Unit = win.panel.rebuild {
        val p = win.panel
        val w = win.width
        val h = win.height
        p.add(Element(0f, -0.02f, w, h, Shaders.SHADOW).apply { radius = 0.06f; z = -0.02f; color = floatArrayOf(0f, 0f, 0f, 0.45f) })
        p.add(Element(0f, 0f, w, h, Shaders.GLASS).apply { radius = 0.055f; color = floatArrayOf(0f, 0f, 0f, 0f) })
        p.add(Element(0f, 0.04f, 0.22f, 0.22f, Shaders.IMAGE).apply { radius = 0.11f; tex = win.app.backTex; front = win.app.frontTex })
        label(p, win.app.label, 0f, -0.14f, 0.045f, 600, 12f)
        p.add(Element(0f, 0f, w, h, Shaders.IMAGE).apply { radius = 0.055f; tex = win.tex; window = win; alpha = 0f; z = 0.001f })

        val y = -h / 2 - 0.15f
        button(p, Glyph.NEAR, 0.475f, y, 0.115f, glass = true) { push(win, 1 / 1.4f) }
        button(p, Glyph.FAR, 0.61f, y, 0.115f, glass = true) { push(win, 1.4f) }
        button(p, Glyph.CLOSE, -0.745f, y, 0.115f, glass = true) { close(win) }
        button(p, Glyph.BACK, -0.61f, y, 0.115f, glass = true) { back(win) }
        button(p, Glyph.APPS, -0.475f, y, 0.115f, glass = true) { setHome(true) }
        button(p, Glyph.CINEMA, -0.34f, y, 0.115f, selected = cinema === win, glass = cinema !== win) { toggleCinema(win) }
        p.add(Element(0f, y, 0.23f, 0.026f, Shaders.SOLID).apply { radius = 0.013f; color = floatArrayOf(1f, 1f, 1f, 0.75f); grab = true; hitPad = 0.04f })
        button(p, Glyph.ROTATE, -0.205f, y, 0.115f, glass = true) { if (win.flip(true)) buildWindow(win) }
        button(p, Glyph.MINUS, 0.205f, y, 0.115f, glass = true) { resize(win, -0.12f) }
        button(p, Glyph.PLUS, 0.34f, y, 0.115f, glass = true) { resize(win, 0.12f) }
        // Bottom-right corner: grab and drag to change width and height independently.
        p.add(Element(w / 2 + 0.026f, -h / 2 - 0.027f, 0.1f, 0.1f, Shaders.IMAGE).apply {
            tex = text.glyph(Glyph.CORNER).id
            color = floatArrayOf(1f, 1f, 1f, 0.85f)
            corner = true
            hitPad = 0.015f
            z = 0.01f
        })
    }

    /** Places the window at the given distance along the gaze; snaps it to a scanned wall if one is in the way. */
    private fun place(win: AppWindow, yaw: Float, pitch: Float, distance: Float) {
        val p = win.panel
        val dir = FloatArray(3)
        Panel.direction(yaw, pitch, dir)
        var d = distance.coerceIn(0.6f, Room.MAX_DISTANCE)
        p.targetYaw = yaw
        p.targetPitch = pitch
        val wall = if (room.active) room.hit(eye, dir) else null
        if (wall != null && d > wall.distance - 0.35f) {
            d = (wall.distance - 0.05f).coerceAtLeast(0.5f)
            if (wall.vertical) {
                // Like a picture on the wall: parallel to the surface.
                p.targetYaw = deg(atan2(wall.normal[0], wall.normal[2]))
                p.targetPitch = 0f
            }
        }
        for (i in 0..2) p.targetPos[i] = eye[i] + dir[i] * d
        win.distance = d
        // A distant window grows like a giant screen, so text stays readable.
        p.targetScale = (d / 2f).pow(0.85f)
    }

    /** Cinema: the window becomes a giant screen ahead, the surroundings dim, other windows hide. */
    private fun toggleCinema(win: AppWindow) {
        if (cinema === win) {
            exitCinema(true)
            buildWindow(win)
            return
        }
        exitCinema(true)
        val p = win.panel
        cinemaBack = floatArrayOf(
            p.targetPos[0], p.targetPos[1], p.targetPos[2], p.targetYaw, p.targetPitch, p.targetScale, win.distance,
            if (win.movedByUser) 1f else 0f,
        )
        cinema = win
        focused = win
        dockDirty = true
        place(win, deg(atan2(headNow[8], headNow[10])), 3f, 4.5f)
        // Make it span ~70 degrees (relative to the wall distance if snapped).
        p.targetScale = (1.4f * win.distance / win.width).coerceIn(1f, 9f)
        environment.dim = 1f
        buildWindow(win)
        toast("Cinema mode. Press the screen button to exit")
    }

    private fun exitCinema(restore: Boolean) {
        val win = cinema ?: return
        cinema = null
        environment.dim = 0f
        if (!restore || win.closed) return
        val p = win.panel
        val s = cinemaBack
        for (i in 0..2) p.targetPos[i] = s[i]
        p.targetYaw = s[3]
        p.targetPitch = s[4]
        p.targetScale = s[5]
        win.distance = s[6]
        win.movedByUser = s[7] > 0f
        buildWindow(win)
    }

    /** Lines up all windows on an arc in front of the gaze direction. */
    private fun gather() {
        exitCinema(false)
        if (windows.isEmpty()) return
        val yaw = deg(atan2(headNow[8], headNow[10]))
        for (p in listOf(home, status)) { p.yaw = yaw; p.targetYaw = yaw }
        tabs.yaw = yaw + 29f; tabs.targetYaw = tabs.yaw
        windows.forEach { it.movedByUser = false }
        arrange()
        setHome(false)
        toast("Janelas reunidas à frente")
    }

    private fun openWrist() {
        // Slightly above the fingertips, in the direction of the hand.
        var x = 0f
        var top = -9f
        for (i in 0 until 10 step 2) { x += tipTarget[i] / 5; top = maxOf(top, tipTarget[i + 1]) }
        val dir = FloatArray(3)
        toWorld(x, top + 0.12f, dir)
        wrist.yaw = deg(atan2(-dir[0], -dir[2])); wrist.targetYaw = wrist.yaw
        wrist.pitch = deg(asin(dir[1].coerceIn(-1f, 1f))).coerceIn(-50f, 50f); wrist.targetPitch = wrist.pitch
        wrist.alpha = 0f
        wrist.visible = true
        wristUntil = SystemClock.uptimeMillis() + 6000
        buildWrist()
    }

    private fun buildWrist(): Unit = wrist.rebuild {
        val real = prefs.environment == Environment.CAMERA
        val items = buildList {
            add(Triple(Glyph.APPS, "Início") { if (windows.isNotEmpty()) setHome(!homeVisible) })
            add(Triple(Glyph.ARRANGE, "Reunir") { gather() })
            add(Triple(Glyph.RECENTER, "Centralizar") { host.recenter() })
            add(Triple(Glyph.MIC, "Voz") { host.requestVoice() })
            if (real) add(Triple(Glyph.IMMERSE, "Imersão $immersion%") {
                setImmersion(if (immersion >= 100) 0 else if (immersion >= 50) 100 else 50)
                toast(if (immersion == 0) "Mundo real" else "Imersão $immersion%")
                if (tab == Tab.ENVIRONMENTS) buildHome()
            })
        }
        val step = 0.2f
        val w = items.size * step + 0.06f
        wrist.add(Element(0f, -0.02f, w, 0.27f, Shaders.GLASS).apply { radius = 0.08f; color = floatArrayOf(0f, 0f, 0f, 0.15f) })
        for ((i, item) in items.withIndex()) {
            val x = (i - (items.size - 1) / 2f) * step
            button(wrist, item.first, x, 0.025f, 0.13f, glass = true) {
                wrist.visible = false
                item.third()
            }
            label(wrist, item.second, x, -0.1f, 0.032f, 600, 6f).z = 0.006f
        }
    }

    private fun push(win: AppWindow, factor: Float) {
        val p = win.panel
        val to = FloatArray(3) { p.targetPos[it] - eye[it] }
        val d = hypot(hypot(to[0], to[1]), to[2]).coerceAtLeast(0.1f)
        win.movedByUser = true
        place(win, deg(atan2(-to[0], -to[2])), deg(asin(to[1] / d)), d * factor)
        showDistance(win)
    }

    private fun showDistance(win: AppWindow) {
        val text = String.format(Locale.getDefault(), "%.1f m", win.distance)
        if (text != toastText || !toast.visible) toast(text)
        toastUntil = SystemClock.uptimeMillis() + 1200
    }

    // ---------------------------------------------------------------- room scanning

    fun startScan() {
        scanning = true
        room.findPlanes(true)
        scanShown = -1
        environment.select(Environment.CAMERA)
        scan.yaw = rayYaw()
        scan.targetYaw = scan.yaw
    }

    /** The camera stopped (heat or error): don't get stuck on the scan screen. */
    fun cancelScan(message: String) {
        if (scanning) finishScan(message) else toast(message)
    }

    private fun finishScan(message: String) {
        scanning = false
        room.findPlanes(false)
        environment.select(prefs.environment)
        recentered()
        toast(message)
    }

    private fun updateScan() {
        // The text follows the gaze with a slight lag and holds still for small movements so its button can be aimed at.
        val headYaw = deg(atan2(headNow[8], headNow[10]))
        if (abs(angle(headYaw - scan.targetYaw)) > 22f) scan.targetYaw = headYaw
        val value = (room.progress * 100).toInt()
        val shown = if (room.tracked) value else -2
        if (shown != scanShown) {
            scanShown = shown
            scan.rebuild {
                scan.add(Element(0f, 0f, 1.06f, 0.40f, Shaders.GLASS).apply { radius = 0.08f; color = floatArrayOf(0f, 0f, 0f, 0.15f) })
                label(scan, "Scan your room", 0f, 0.13f, 0.056f, 700).z = 0.005f
                label(
                    scan, if (room.tracked) "Slowly look around, at the walls and the floor" else "Move a little side to side, finding position",
                    0f, 0.06f, 0.036f, 500,
                ).z = 0.005f
                scan.add(Element(0f, 0f, 0.8f, 0.022f, Shaders.SOLID).apply { radius = 0.011f; color = floatArrayOf(1f, 1f, 1f, 0.2f); z = 0.004f })
                val w = 0.8f * (value / 100f).coerceAtLeast(0.03f)
                scan.add(Element(-0.4f + w / 2, 0f, w, 0.022f, Shaders.SOLID).apply { radius = 0.011f; z = 0.006f })
                scan.add(Element(0f, -0.11f, 0.34f, 0.095f, Shaders.SOLID).apply {
                    radius = 0.0475f
                    color = floatArrayOf(1f, 1f, 1f, 0.22f)
                    onClick = { finishScan(if (room.walls.isEmpty()) "No surfaces found. You can rescan from Settings" else "Done. Grab a window by its bar to push it away") }
                })
                label(scan, if (value >= 35) "Enough" else "Skip", 0f, -0.11f, 0.042f, 600).z = 0.008f
            }
        }
        if (value >= 100) finishScan("Room ready. Grab a window by its bar to push it away")
    }

    private fun resize(win: AppWindow, delta: Float) {
        win.size = (win.size + delta).coerceIn(0.5f, 2.5f)
        buildWindow(win)
    }

    fun close(win: AppWindow) {
        if (!windows.remove(win)) return
        if (cinema === win) exitCinema(false)
        if (pressed?.element?.window === win) pressed = null
        hit = null
        win.closed = true
        host.closeWindow(win)
        win.releaseTexture()
        arrange()
        if (windows.isEmpty()) setHome(true)
    }

    fun closeAll() {
        windows.toList().forEach(::close)
    }
    fun openWindows(): List<AppWindow> = windows.toList()

    fun onDisplayRotated(displayId: Int) {
        val win = windows.firstOrNull { it.displayId == displayId } ?: return
        if (win.flip(false)) buildWindow(win)
    }

    private fun back(win: AppWindow) {
        for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP))
            shell.call { it.key(win.displayId, action, KeyEvent.KEYCODE_BACK, 0) }
    }

    private fun setHome(visible: Boolean) {
        homeVisible = visible || windows.isEmpty()
        if (homeVisible) {
            dockQuick = false
            dockDirty = true
            exitCinema(true)
            // The home view opens in the current gaze direction.
            val yaw = rayYaw()
            if (abs(angle(yaw - home.yaw)) > 25f) {
                home.yaw = yaw; home.targetYaw = yaw
                tabs.yaw = yaw + 29f; tabs.targetYaw = tabs.yaw
                status.yaw = yaw; status.targetYaw = yaw
            }
            if (tab != Tab.APPS) show(Tab.APPS)
        }
    }

    /** Physical back key: back inside an app, exit on the home view. */
    fun onBack() {
        if (scanning) return finishScan("Scan skipped")
        val win = focused
        if (!homeVisible && win != null) back(win) else host.exit()
    }

    fun onHome() {
        if (scanning) return
        if (windows.isNotEmpty()) setHome(!homeVisible)
    }

    /** Bluetooth keyboard keys go to the focused app. */
    fun onKey(action: Int, code: Int, meta: Int): Boolean {
        val win = focused ?: return false
        if (homeVisible) return false
        shell.call { it.key(win.displayId, action, code, meta) }
        return true
    }

    fun onScroll(h: Float, v: Float) {
        val target = hit ?: return
        val win = target.element?.window
        if (win != null) win.scroll(target.x / win.width + 0.5f, 0.5f - target.y / win.height, h, v)
        else if (homeVisible && tab == Tab.APPS && v != 0f) goTo(page + if (v < 0) 1 else -1)
    }

    fun recentered() {
        // While the room is tracked the world is fixed; only the UI moves to the gaze direction.
        val yaw = if (room.active) deg(atan2(headNow[8], headNow[10])) else 0f
        for (p in listOf(home, status)) { p.yaw = yaw; p.targetYaw = yaw }
        tabs.yaw = yaw + 29f; tabs.targetYaw = tabs.yaw
        if (!room.active) windows.forEach { it.movedByUser = false }
        arrange()
    }

    // ---------------------------------------------------------------- pointer

    private fun rayYaw() = deg(atan2(-ray[0], -ray[2]))
    private fun rayPitch() = deg(asin(ray[1].coerceIn(-1f, 1f)))

    /** If [active] is false (single-screen mode, not touching), no highlight is shown. */
    fun setRay(x: Float, y: Float, z: Float, active: Boolean) {
        pointerActive = active
        ray[0] = x; ray[1] = y; ray[2] = z
    }

    fun setHead(position: FloatArray) = position.copyInto(eye)

    /** Every frame after [setRay]: if a hand is visible, moves the pointer between the fingertips. */
    fun pointWithHand(head: FloatArray, dt: Float, stereo: Boolean, touching: Boolean) {
        head.copyInto(headNow)
        if (!handSeen || touching) return
        pointerActive = true
        if (handFresh) {
            tipTarget.copyInto(tips)
            handFresh = false
        }
        for (i in 0 until 10 step 2) {
            val dx = tipTarget[i] - tips[i]
            val dy = tipTarget[i + 1] - tips[i + 1]
            // Damp jitter when slow, don't lag when fast.
            val k = 1f - exp(-dt * (9f + 130f * hypot(dx, dy)))
            tips[i] += dx * k
            tips[i + 1] += dy * k
        }
        handNow[0] = (tips[0] + tips[2]) / 2
        handNow[1] = (tips[1] + tips[3]) / 2
        val now = SystemClock.uptimeMillis()
        if (!handPressed) {
            if (closeness < 0.55f) {
                handNow.copyInto(aimAt)
                aimTime = now
            }
            val fade = exp(-dt * 8f)
            handShift[0] *= fade
            handShift[1] *= fade
        }
        headGaze = stereo && !prefs.handPointer
        aimHand()
    }

    private fun aimHand() {
        if (headGaze) {
            // Gaze selection: while pressed, the hand's motion moves the pointer, not the head.
            val start = gazeStart ?: return
            val yaw = rad(start[0] - (handNow[0] - handPressAt[0]) * 65f)
            val pitch = rad((start[1] + (handNow[1] - handPressAt[1]) * 65f).coerceIn(-85f, 85f))
            ray[0] = -sin(yaw) * cos(pitch); ray[1] = sin(pitch); ray[2] = -cos(yaw) * cos(pitch)
        } else toWorld(handNow[0] + handShift[0], handNow[1] + handShift[1], ray)
    }

    /** World direction from view-angle tangents. */
    private fun toWorld(x: Float, y: Float, out: FloatArray) {
        val n = hypot(hypot(x, y), 1f)
        for (i in 0..2) out[i] = (headNow[i] * x + headNow[4 + i] * y - headNow[8 + i]) / n
    }

    fun handAt(points: FloatArray, close: Float, depth: Float, palm: Float = 0f) {
        points.copyInto(tipTarget)
        closeness = close
        // If an open palm faces the user for a moment, the wrist menu opens.
        val now = SystemClock.uptimeMillis()
        if (prefs.wristMenu && !scanning && !isDown && palm > 0.5f && close < 0.35f) {
            if (palmSince == 0L) palmSince = now
            else if (now - palmSince > 450 && !wrist.visible) openWrist()
            if (wrist.visible) wristUntil = maxOf(wristUntil, now + 2500)
        } else palmSince = 0L
        if (!handSeen) {
            handSeen = true
            handFresh = true
            handDepth = depth
            handShift.fill(0f)
        }
        handDepth += (depth - handDepth) * 0.25f
    }

    fun handGone() {
        handSeen = false
        closeness = 0f
    }

    fun handPress() {
        if (isDown) return
        handPressed = true
        handNow.copyInto(handPressAt)
        gazeStart = floatArrayOf(rayYaw(), rayPitch())
        // The cursor drifts while the fingers close; click where the user aimed just before.
        val sx = aimAt[0] - handNow[0]
        val sy = aimAt[1] - handNow[1]
        if (SystemClock.uptimeMillis() - aimTime < 600 && hypot(sx, sy) < 0.12f) {
            handShift[0] = sx
            handShift[1] = sy
        }
        aimHand()
        depthAtPress = handDepth
        press()
    }

    fun handRelease() {
        if (!handPressed) return
        release()
        handPressed = false
        gazeStart = null
    }

    /** true if the press landed on something. */
    fun press(): Boolean {
        if (isDown) return true
        val h = pick()
        hit = h
        pressed = h
        isDown = true
        downAt = SystemClock.uptimeMillis()
        longFired = false
        swiped = false
        // Pressing outside the wrist menu closes it.
        if (wrist.visible && h?.panel !== wrist) wrist.visible = false
        val e = h?.element
        if (e?.window != null) {
            focus(e.window!!)
            e.window!!.touchDown(h.x / e.w + 0.5f, 0.5f - h.y / e.h, handPressed)
        }
        pressYaw = rayYaw()
        pressPitch = rayPitch()
        grabYaw = rayYaw()
        grabPitch = rayPitch()
        if (e?.grab == true) {
            windows.firstOrNull { it.panel === h.panel }?.let(::focus)
            // Direction and distance of the window center as seen from the head.
            val to = FloatArray(3) { h.panel.pos[it] - eye[it] }
            grabDistance = hypot(hypot(to[0], to[1]), to[2]).coerceAtLeast(0.3f)
            grabYaw = angle(deg(atan2(-to[0], -to[2])) - grabYaw)
            grabPitch = deg(asin((to[1] / grabDistance).coerceIn(-1f, 1f))) - grabPitch
        }
        return e != null
    }

    private fun focus(win: AppWindow) {
        if (focused !== win) { focused = win; dockDirty = true }
    }

    private fun drag() {
        val p = pressed ?: return
        val e = p.element
        val win = e?.window
        when {
            win != null -> if (p.panel.intersect(eye, ray, tmp)) win.touchMove(tmp[0] / e.w + 0.5f, 0.5f - tmp[1] / e.h)
            e?.corner == true -> {
                val w = windows.firstOrNull { it.panel === p.panel } ?: return
                if (!p.panel.intersect(eye, ray, tmp)) return
                // Doubled around the center: the window grows equally on both sides and stays in place.
                val nw = w.clampMeters((tmp[0] - 0.026f) * 2)
                val nh = w.clampMeters((-tmp[1] - 0.027f) * 2)
                val old = w.preview
                if (old == null || abs(old[0] - nw) > 0.004f || abs(old[1] - nh) > 0.004f) {
                    w.preview = floatArrayOf(nw, nh)
                    buildWindow(w)
                }
            }
            e?.grab == true -> {
                val w = windows.firstOrNull { it.panel === p.panel } ?: return
                w.movedByUser = true
                // Reaching forward pushes the window away, pulling back brings it closer.
                val reach = if (handPressed && depthAtPress > 0.05f) handDepth / depthAtPress else 1f
                val factor = if (abs(reach - 1f) < 0.06f) 1f else (reach - if (reach > 1f) 0.06f else -0.06f).coerceIn(0.4f, 2.5f).pow(3f)
                place(w, rayYaw() + grabYaw, (rayPitch() + grabPitch).coerceIn(-60f, 60f), grabDistance * factor)
                if (room.active || factor != 1f) showDistance(w)
            }
            p.panel === home && tab == Tab.APPS -> {
                val moved = angle(rayYaw() - grabYaw)
                if (!swiped && !longFired && abs(moved) > if (handPressed) 10f else 6f) {
                    swiped = true
                    goTo(page + if (moved > 0) 1 else -1)
                }
            }
        }
        if (e?.onLong != null && !longFired && !swiped && !handPressed && SystemClock.uptimeMillis() - downAt > 800 && hit?.element === e) {
            longFired = true
            e.onLong?.invoke()
        }
    }

    fun release() {
        if (!isDown) return
        isDown = false
        val p = pressed
        pressed = null
        val e = p?.element ?: return
        if (e.window != null) e.window!!.touchUp()
        else if (e.corner) windows.firstOrNull { it.panel === p.panel }?.let { w ->
            w.preview?.let { (pw, ph) -> w.preview = null; w.resizeTo(pw, ph) }
            buildWindow(w)
        }
        else if (!longFired && !swiped) {
            // Small slips during a hand press must not cancel the click.
            val steady = handPressed && hypot(angle(rayYaw() - pressYaw), rayPitch() - pressPitch) < 6f
            if (steady || hit?.element === e) e.onClick?.invoke()
        }
    }

    private fun panels(): List<Panel> = buildList {
        if (wrist.alpha > 0.01f) add(wrist)
        if (toast.alpha > 0.01f) add(toast)
        if (status.alpha > 0.01f) add(status)
        if (tabs.alpha > 0.01f) add(tabs)
        if (dock.alpha > 0.01f) add(dock)
        if (home.alpha > 0.01f) add(home)
        if (scan.alpha > 0.01f) add(scan)
        // Nearer windows cover farther ones.
        windows.sortedBy { w -> hypot(hypot(w.panel.pos[0] - eye[0], w.panel.pos[1] - eye[1]), w.panel.pos[2] - eye[2]) - if (w === focused) 0.3f else 0f }
            .forEach { add(it.panel) }
    }

    private fun pick(): Hit? {
        if (!pointerActive) return null
        for (panel in panels()) {
            if (!panel.visible || panel.alpha < 0.4f || !panel.intersect(eye, ray, tmp)) continue
            val (x, y, t) = tmp
            var blocked = false
            for (i in panel.elements.indices.reversed()) {
                val e = panel.elements[i]
                if (e.alpha < 0.4f || !(e.interactive || e.blocks)) continue
                if (abs(x - e.x) <= e.w / 2 + e.hitPad && abs(y - e.y) <= e.h / 2 + e.hitPad) {
                    if (e.interactive) return Hit(panel, e, x - e.x, y - e.y, t)
                    blocked = true
                }
            }
            if (blocked) return Hit(panel, null, x, y, t)
        }
        // Allow page swipes from empty space too.
        if (homeVisible && !scanning && home.intersect(eye, ray, tmp) && abs(tmp[0]) < 0.95f && abs(tmp[1]) < 0.75f) return Hit(home, null, tmp[0], tmp[1], tmp[2])
        return null
    }

    private fun updateDwell(dt: Float) {
        val e = hit?.element
        if (!prefs.dwell || handSeen || isDown || e == null || e.grab) {
            dwell = 0f
            dwellElement = e
            return
        }
        val still = ray[0] * dwellRay[0] + ray[1] * dwellRay[1] + ray[2] * dwellRay[2] > DWELL_COS
        if (e !== dwellElement || (e.window != null && !still)) {
            dwellElement = e
            ray.copyInto(dwellRay)
            dwell = 0f
            dwellSpent = false
        }
        if (dwellSpent) return
        dwell += dt / if (e.window != null) 1.5f else 1.1f
        if (dwell >= 1f) {
            dwell = 0f
            dwellSpent = true
            press()
            release()
            // If the button rebuilt the panel, the new element must not count as a "new gaze".
            hit = pick()
            dwellElement = hit?.element
        }
    }

    // ---------------------------------------------------------------- frame

    fun update(dt: Float) {
        val now = SystemClock.uptimeMillis()
        val ease = 1f - exp(-dt * 9f)
        environment.update(dt)
        refreshStatus()
        if (toast.visible && now > toastUntil) toast.visible = false
        if (scanning) updateScan()
        scan.visible = scanning
        home.visible = homeVisible && !scanning
        tabs.visible = home.visible
        status.visible = home.visible || voiceStatus.isNotEmpty()
        dock.visible = prefs.desktopDock && !homeVisible && !scanning && cinema == null && windows.isNotEmpty()
        dock.targetYaw = home.targetYaw
        if (dock.visible && dockDirty) { buildDock(); dockDirty = false }
        val grabbing = isDown && pressed?.element?.grab == true
        wallAlpha += ((if (scanning) 1f else if (grabbing) 0.8f else 0f) - wallAlpha) * ease
        pageAnim += (page - pageAnim) * ease
        if (wrist.visible) {
            if (hit?.panel === wrist) wristUntil = maxOf(wristUntil, now + 2000)
            if (now > wristUntil || scanning) wrist.visible = false
        }
        for (p in listOf(home, tabs, status, toast, scan, wrist, dock)) p.update(ease, eye)
        for (w in windows) {
            w.panel.visible = !homeVisible && !scanning && (cinema == null || cinema === w)
            w.panel.update(if (isDown && pressed?.panel === w.panel) 1f - exp(-dt * 16f) else ease, eye)
            w.updateTexture()
            w.panel.elements.firstOrNull { it.window != null }?.let {
                it.alpha += ((if (w.hasFrame && w.hadContent) 1f else 0f) - it.alpha) * ease
            }
        }
        if (tab == Tab.APPS) layoutPages()

        hit = pick()
        if (isDown) drag()
        updateDwell(dt)
        val over = hit?.element
        for (p in panels()) for (e in p.elements) {
            val target = if (e === over && (e.onClick != null || e.grab)) 1f else 0f
            e.hover += (target - e.hover) * ease
            e.press += ((if (isDown && pressed?.element === e) 1f else 0f) - e.press) * ease
        }
    }

    private fun layoutPages() {
        var index = 0
        // On opening, icons glide in from outside.
        val spread = 1f + (1f - home.alpha) * 0.35f
        var previous: Element? = null
        for (e in home.elements) {
            if (e.page < 0) continue
            val (gx, gy) = slot(index / 2 % PER_PAGE)
            val offset = e.page - pageAnim
            e.x = gx * spread + offset * 1.7f
            e.y = gy * spread + if (index % 2 == 0) 0.03f else -0.115f
            e.alpha = (1f - abs(offset) * 1.4f).coerceIn(0f, 1f)
            if (index % 2 == 1) previous?.let { e.z = it.hover * 0.02f }
            previous = e
            index++
        }
    }

    fun draw(head: FloatArray, viewProj: FloatArray, tan: FloatArray) {
        environment.draw(head, tan, viewProj, eye)
        Matrix.transposeM(headInv, 0, head, 0)
        glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        for (program in arrayOf(quad, quadExternal)) {
            program.use()
            glUniformMatrix4fv(program["uViewProj"], 1, false, viewProj, 0)
            glUniformMatrix4fv(program["uHeadInv"], 1, false, headInv, 0)
            glUniform3fv(program["uEye"], 1, eye, 0)
            glUniform1i(program["uTex"], 1)
            glUniform1i(program["uEnv"], 0)
            glUniform1i(program["uCamera"], if (environment.isCamera) 1 else 0)
            glUniform2f(program["uCamTan"], Environment.CAM_TAN_X, Environment.CAM_TAN_Y)
            glUniform1f(program["uFade"], environment.fade)
        }
        if (wallAlpha > 0.02f) drawWalls(viewProj)
        Gl.bind(0, environment.texture)
        for (panel in panels().asReversed()) for (e in panel.elements) drawElement(panel, e)
        drawPointer()
    }

    private fun drawWalls(viewProj: FloatArray) {
        wallProgram.use()
        glUniformMatrix4fv(wallProgram["uViewProj"], 1, false, viewProj, 0)
        glUniform1f(wallProgram["uAlpha"], wallAlpha)
        glBindBuffer(GL_ARRAY_BUFFER, 0)
        glEnableVertexAttribArray(0)
        glDisableVertexAttribArray(1)
        for (w in room.walls) {
            glUniformMatrix4fv(wallProgram["uModel"], 1, false, w.matrix, 0)
            glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, w.buffer)
            glDrawArrays(GL_TRIANGLE_FAN, 0, w.polygon.size / 2)
        }
    }

    private fun drawElement(panel: Panel, e: Element) {
        val alpha = e.alpha * panel.alpha
        if (alpha < 0.01f) return
        val program = if (e.window != null) quadExternal else quad
        program.use()
        val scale = 1f - e.press * 0.05f
        place(panel.matrix, e.x, e.y, e.z + e.lift * e.hover * 0.6f, scale)
        glUniformMatrix4fv(program["uModel"], 1, false, model, 0)
        glUniform1i(program["uMode"], e.mode)
        glUniform2f(program["uSize"], e.w, e.h)
        glUniform1f(program["uPad"], if (e.mode == Shaders.SHADOW) 0.14f else 0.006f)
        glUniform1f(program["uRadius"], e.radius)
        glUniform1f(program["uAlpha"], alpha)
        glUniform1f(program["uHover"], e.hover)
        glUniform4fv(program["uColor"], 1, e.color, 0)
        val h = hit
        if (h != null && h.element === e) glUniform2f(program["uHit"], h.x, h.y)
        if (e.window != null) {
            glUniformMatrix4fv(program["uTexM"], 1, false, e.window!!.texMatrix, 0)
            Gl.bind(1, e.tex, GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
        } else if (e.tex != 0) {
            Gl.bind(1, e.tex)
        }
        drawUnit()
        if (e.front != 0) {
            place(panel.matrix, e.x, e.y, e.z + 0.004f + e.lift * e.hover, scale * (1f + 0.05f * e.hover))
            glUniformMatrix4fv(program["uModel"], 1, false, model, 0)
            glUniform1f(program["uHover"], 0f)
            Gl.bind(1, e.front)
            drawUnit()
        }
    }

    private fun drawPointer() {
        if (!pointerActive) return
        val t = (hit?.t ?: 2f) * 0.97f
        billboard(ray, t)
        quad.use()
        glUniformMatrix4fv(quad["uModel"], 1, false, model, 0)
        glUniform1f(quad["uPad"], 0.004f)
        glUniform1f(quad["uHover"], 0f)
        glUniform1f(quad["uAlpha"], 1f)
        glUniform4f(quad["uColor"], 1f, 1f, 1f, 0.85f)
        val size = t * if (isDown) 0.009f else 0.013f
        glUniform1i(quad["uMode"], Shaders.SOLID)
        glUniform2f(quad["uSize"], size, size)
        glUniform1f(quad["uRadius"], size / 2)
        drawUnit()
        val ring = if (handSeen) closeness.coerceAtLeast(0.01f) else if (dwell > 0.12f) dwell else 0f
        if (ring > 0f) {
            glUniform1i(quad["uMode"], Shaders.RING)
            glUniform2f(quad["uSize"], t * 0.042f, t * 0.042f)
            glUniform1f(quad["uParam"], ring)
            drawUnit()
        }
        if (handSeen) drawFingertips(t)
    }

    private fun billboard(dir: FloatArray, t: Float) {
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, eye[0] + dir[0] * t, eye[1] + dir[1] * t, eye[2] + dir[2] * t)
        Matrix.rotateM(model, 0, deg(atan2(-dir[0], -dir[2])), 0f, 1f, 0f)
        Matrix.rotateM(model, 0, deg(asin(dir[1].coerceIn(-1f, 1f))), 1f, 0f, 0f)
    }

    /** A marker on each fingertip; the selecting thumb and index finger stand out. */
    private fun drawFingertips(depth: Float) {
        // The camera image sits at infinity; markers must too, so they line up with the finger in both eyes.
        val t = if (environment.realWorld) 20f else depth
        val dir = FloatArray(3)
        for (i in 0 until 10 step 2) {
            val main = i < 4
            toWorld(tips[i], tips[i + 1], dir)
            billboard(dir, t)
            glUniformMatrix4fv(quad["uModel"], 1, false, model, 0)
            for (glow in 0..1) {
                val size = t * (if (main) 0.022f else 0.012f) * if (glow == 0) 1.9f else 1f
                glUniform1i(quad["uMode"], Shaders.SOLID)
                if (main && closeness > 0.97f) glUniform4f(quad["uColor"], 0.35f, 0.9f, 0.5f, if (glow == 0) 0.25f else 0.95f)
                else glUniform4f(quad["uColor"], 0.45f, 0.75f, 1f, (if (glow == 0) 0.22f else 0.95f) * if (main) 1f else 0.6f)
                glUniform2f(quad["uSize"], size, size)
                glUniform1f(quad["uRadius"], size / 2)
                drawUnit()
            }
        }
    }

    private fun place(panel: FloatArray, x: Float, y: Float, z: Float, scale: Float) {
        Matrix.translateM(model, 0, panel, 0, x, y, z)
        if (scale != 1f) Matrix.scaleM(model, 0, scale, scale, 1f)
    }

    private fun drawUnit() {
        glBindBuffer(GL_ARRAY_BUFFER, unit)
        glEnableVertexAttribArray(0)
        glDisableVertexAttribArray(1)
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, 0)
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
    }

    companion object {
        const val PER_PAGE = 13
        const val MAX_WINDOWS = 3
        private val DWELL_COS = cos(rad(1.3f))

        /** 4-5-4 honeycomb layout. */
        fun slot(i: Int): Pair<Float, Float> = when {
            i < 4 -> (i - 1.5f) * 0.32f to 0.345f
            i < 9 -> (i - 6f) * 0.32f to 0f
            else -> (i - 10.5f) * 0.32f to -0.345f
        }

        private fun deg(r: Float) = (r * 180.0 / PI).toFloat()
        private fun rad(d: Float) = (d * PI / 180.0).toFloat()
        private fun angle(d: Float) = ((d + 540f) % 360f + 360f) % 360f - 180f
    }
}
