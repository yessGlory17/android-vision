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
        fun launchInDesktop(window: AppWindow, app: AppEntry)
        fun launchChatIn(window: AppWindow, app: AppEntry)
        fun launchSearchIn(window:AppWindow,query:String)
        fun readClipboard(request:Long)
        fun writeClipboard(request:Long,value:String)
        fun closeWindow(window: AppWindow)
        fun launchOnPhone(component: String)
        fun settingsChanged()
        fun retryHands()
        fun recenter()
        fun rescan()
        /** Retries if the shell service hasn't started. */
        fun reconnect()
        fun volume(step: Int): String
        fun mediaCommand(kind:VoiceCommand.Kind)
        fun exit()
        fun requestVoice()
        fun requestAssistantVoice()
        fun companionComment(text:String)
        fun commandFeedback(text:String)
        fun toggleWake()
        fun replayAssistant()
        fun silenceAssistant()
    }

    private enum class Tab { APPS, WORKSPACE, ENVIRONMENTS, SETTINGS, ASSISTANT, CALIBRATION, DESKTOP }

    private val quad = Program(Shaders.QUAD_V, Shaders.quadF(false))
    private val quadExternal = Program(Shaders.QUAD_V, Shaders.quadF(true))
    private val unit = Gl.buffer(floatArrayOf(-.5f, -.5f, .5f, -.5f, -.5f, .5f, .5f, .5f))
    val environment = Environment(::drawUnit)
    private val text = TextPainter(context)

    private val mascot=Panel(dist=3.15f,free=true)
    private val mascotWorld=MascotWorld()
    private val mascotRoutine=MascotRoutine()
    private var mascotAutomaticClip=false
    private var mascotLastInput=0L
    private val mascotPathA=FloatArray(3)
    private val mascotPathB=FloatArray(3)
    private val mascotShadow=Panel(pitch=-90f,dist=3.15f,free=true).apply {
        add(Element(0f,0f,.48f,.19f,Shaders.SHADOW).apply { radius=.09f;color=floatArrayOf(0f,0f,0f,.27f);blocks=false })
    }
    private val mascotContext=context.applicationContext
    private val v9=V9Library(mascotContext)
    private val mascotTransition=V9Transition()
    private val mascotIdleBudget=V9SpriteIdleBudget()
    private val mascotDirect=V9DirectInteraction()
    private var directTouch=false
    fun beginDirectTouch(){directTouch=true}
    fun endDirectTouch(){directTouch=false;pinchOrigin=null}
    private var pinchOrigin:V9Navigation.Point?=null
    fun beginMascotPinch():Boolean{
        if(!directTouch||!v9.available||pressed?.panel!==mascot)return false
        mascotDirect.cancel();gestureMoved=true;pinchOrigin=living.point
        return true
    }
    fun mascotPinch(ratio:Float){
        val origin=pinchOrigin?:return
        val viewer=livingWorld.local(eye[0],eye[2])
        val distance=V9Navigation.distance(origin,viewer)
        if(distance<.01f)return
        val scale=V9TouchDepth.distance(distance,ratio)/distance
        val next=V9Navigation.bounded(V9Navigation.Point(viewer.x+(origin.x-viewer.x)*scale,viewer.z+(origin.z-viewer.z)*scale))
        if(V9Navigation.distance(next,viewer)>=.89f&&living.relocate(next,livingObstacles())){
            mascotFollow=false;mascotStay=true;mascotRestOnArrival=false;mascotSummon=null;mascotArrival.cancel()
        }
    }
    private var mascotVisualKey=""
    private var mascotVisualMirror=false
    private val mascotSocial=V9Social()
    private val mascotSocialPos=FloatArray(3)
    private val mascotAudio=mascotContext.getSystemService(android.media.AudioManager::class.java)
    private var mediaPollAt=0L
    private var mediaActive=false
    private val mediaPresence=V9MediaPresence()
    private val living=V9Behavior(v9.clips)
    private val livingWorld=V9World()
    private var livingWelcomed=false
    private val mascotTextures=MinervaMascot.textures(context)
    private val animationAvailable=MascotAnimationAtlas.available(context) || MascotAnimationAtlas.available(context,true)
    private var animationTextures=intArrayOf()
    private var loadedClip:MascotMotion.Clip?=null
    private var playingClip:MascotMotion.Clip?=null
    private var animationElapsed=0f
    private var mascotPose=0
    private var mascotUntil=0L
    private var mascotManual=false
    private var mascotWelcomed=false
    private val home = Panel(dist = 2f)
    private val tabs = Panel(yaw = 29f, dist = 2f)
    private val status = Panel(pitch = 19.5f, dist = 2f)
    private val dock = Panel(pitch = DragPlacement.DOCK_DEFAULT_PITCH, dist = 1.65f)
    private var dockCustomized=false
    private var dockStartCustom=false
    private var dockStartYaw=0f
    private var dockStartPitch=DragPlacement.DOCK_DEFAULT_PITCH
    private var grabStartScale=1f
    private var grabFacingYaw=0f
    private var grabFacingPitch=0f
    private val options = Panel(dist = 1.5f)
    private var paletteOpen=false
    private var paletteQuery=""
    private var paletteIndex=0
    private var paletteQueryTex=0
    private data class PaletteAction(val item:CommandSearch.Item,val run:()->Unit)
    private var paletteActions:List<PaletteAction> = emptyList()
    private var paletteMatches:List<PaletteAction> = emptyList()
    private var centerOpen=false
    private var centerRefreshAt=-1L
    private data class CenterReading(val element:Element,val em:Float,val value:()->String,var previous:String="")
    private val centerReadings=mutableListOf<CenterReading>()
    private var optionsBack:(()->Unit)?=null
    private var clipboardOpen=false
    private val clipboard=SpatialClipboard()
    private var clipboardRequest=0L
    private var clipboardBusy=false
    private var clipboardDestination:AppWindow?=null
    private var optionsPage=0
    private var optionsSelected=-1
    private var inputResets=0L
    private var optionsTitle=""
    private var optionsRows:List<Pair<String,()->Unit>> = emptyList()
    private val keyOwners = KeyOwners<AppWindow>()
    private val consumedShortcuts = mutableSetOf<Pair<Int,Int>>()
    private val navigationHud=Panel(dist=1.45f)
    private var navigationSignature=""
    private var navigationReadAt=-1L
    private val heatHud = Panel(dist = 1.65f)
    private var heatSignature = ""
    private var optionYaw = 0f
    private var optionPitch = 0f
    private var optionDistance = 2f
    private var optionTarget: AppWindow? = null
    private var arcMode = false
    private var arcYaw = 0f
    private var arcPitch = 0f
    private data class PresetMember(val window:AppWindow,val pose:GroupMotion.Pose,val minimized:Boolean,val moved:Boolean,val distance:Float)
    private data class PresetUndo(val members:List<PresetMember>,val selected:AppWindow?,val focusedMode:Boolean,
        val arc:Boolean,val yaw:Float,val pitch:Float,val bend:Int,val tilt:Float,val radius:Float,val scale:Float)
    private var presetUndo:PresetUndo?=null
    private var arcBend=-1
    private var arcTilt=0f
    private var arcLayoutDistance=2.2f
    private var arcLayoutScale=(2.2f/2f).pow(.85f)
    private data class GroupStart(val window:AppWindow,val pose:GroupMotion.Pose,val target:GroupMotion.Pose,val moved:Boolean,val distance:Float)
    private var groupStart:List<GroupStart> = emptyList()
    private var groupPivot=GroupMotion.Vec(0f,0f,0f)
    private var groupStartYaw=0f
    private var groupStartPitch=0f
    private var groupRadius=2.2f
    private var dockDirty = true
    private var dockQuick = false
    private val toast = Panel(pitch = -17f, dist = 1.5f)
    private val scan = Panel(pitch = -11f, dist = 1.6f)
    /** Small menu that opens above the hand when the palm faces the user. */
    private val wrist = Panel(dist = 1.2f)
    private val recoveryPanel = Panel(pitch = -22f, dist = 1.45f)
    private val recovery = HandRecovery()
    private var recoverySignature = ""
    private var recoveryAnchorPitch = 0f
    private var recoveryShown = false
    private var wristUntil = 0L
    private var palmSince = 0L
    /** Window in cinema mode and its previous placement (position, yaw, pitch, scale, distance, moved by user). */
    private var cinema: AppWindow? = null
    private var focusMode=false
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
    private val assistantHistory=V9ChatHistory()
    private val commandHistory=V9CommandHistory()
    private var assistantTurn=-1
    private fun refreshAssistantChat(){if(homeVisible&&tab==Tab.ASSISTANT)buildHome()}
    private var launcherFilter = LauncherModel.Filter.ALL
    private var editingPins = false
    private var pins: Set<String> = emptySet()
    private var page = 0
    private var pageCount = 1
    private var statusText = ""
    private var voiceStatus = ""
    private val initiative=V9Initiative()
    private var conversationThinking=false
    private var pendingExpression:String?=null
    private var expressionUntil=0L
    private var expressionAwaitingSpeech=false
    private var expressionReadyAt=0L
    fun conversationExpression(value:String){pendingExpression=value;val now=SystemClock.uptimeMillis();expressionUntil=now+75000L;expressionAwaitingSpeech=prefs.speakAnswers;expressionReadyAt=now+if(expressionAwaitingSpeech)6000L else 0L}
    private var conversationSpeaking=false
    private var conversationListening=false
    fun conversationThinking(active:Boolean){val changed=conversationThinking!=active;conversationThinking=active;if(active){pendingExpression=null;expressionAwaitingSpeech=false};if(changed)refreshAssistantChat()}
    fun conversationSpeech(active:Boolean){val changed=conversationSpeaking!=active;conversationSpeaking=active;if(pendingExpression!=null){if(active)expressionAwaitingSpeech=true else {expressionAwaitingSpeech=false;expressionReadyAt=SystemClock.uptimeMillis()+250L}};if(changed)refreshAssistantChat()}
    private var wakeArmed = false
    private val thumbnails = IntArray(6)
    private var performanceText = "Aguardando medição"
    private var deviceMemory = DeviceMemory()
    private var heatRefreshAt = -1L
    private var performanceLabel: Element? = null
    private var lastStatusAt = 0L

    private val windows = ArrayList<AppWindow>()
    private var lastTextTrimAt=-1L
    private var focused: AppWindow? = null
    private val recentMonitors=RecentMonitors<AppWindow>()
    private var homeVisible = true
    private var waiting: AppEntry? = null

    // Pointer
    private class Hit(val panel: Panel, val element: Element?, val x: Float, val y: Float, val t: Float)

    private val ray = floatArrayOf(0f, 0f, -1f)
    private var pointerActive = true
    private var hit: Hit? = null
    private var pressed: Hit? = null
    private var mascotDragOrigin:V9Navigation.Point?=null
    private var mascotFollow=false
    private var mascotStay=false
    private var mascotSummon:V9Navigation.Point?=null
    private var mascotRestOnArrival=false
    private val mascotArrival=V9Arrival()
    private var mascotFollowAt=0L
    private val mascotFollowRetry=V9FollowRetry()
    private var mascotSummonFailures=0
    private var mascotScrollDepth=0f
    private var mascotFollowEye:V9Navigation.Point?=null
    private var mascotFollowSide=0
    private var mascotDragDepth=3f
    private var mascotDragWorldYaw=0f
    private var isDown = false
    private var downAt = 0L
    private var longFired = false
    private var swiped = false
    private var grabYaw = 0f
    private var grabPitch = 0f
    private var grabDistance = 2f
    private var gestureMoved = false
    private var grabStartDistance = 2f
    private var pendingSnap:SpatialAlignment.Snap?=null
    private var snapWindow:AppWindow?=null
    private var grabInitialYaw = 0f
    private var grabInitialPitch = 0f
    private var resizeInitialW = 0f
    private var resizeInitialH = 0f
    private var resizeStartX = 0f
    private var resizeStartY = 0f
    private val resizePlane = Panel(dist = 2f, free = true)
    private val resizeOrigin = FloatArray(3)
    private val resizeOldTarget = FloatArray(3)
    private var resizeOldScale = 1f
    private var resizeOldYaw = 0f
    private var resizeOldPitch = 0f
    private var resizeOldMoved = false
    private var resizeInitialSize = 1f
    private var pressYaw = 0f
    private var pressPitch = 0f
    /** Head position in the room. */
    private val eye = FloatArray(3)
    // Hand: the target arrives from the camera at ~30/s; the pointer eases toward it every frame.
    private var handSeen = false
    private var lastHandAt = 0L
    private var handNeedsOpen = false
    private val mouse = SpatialMouse()
    private val mouseAnchor = FloatArray(3)
    private var mouseClickHeld = false
    private var mouseDragOccurred = false
    private var mousePresent = false
    private var hoverWindow: AppWindow? = null
    private var contextWindow: AppWindow? = null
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
        thumbnails[WorldCatalog.BEACH] = environment.thumbnail(WorldCatalog.BEACH)
        environment.select(prefs.environment)
        buildTabs()
        buildHome()
    }

    // ---------------------------------------------------------------- UI construction

    fun setApps(list: List<AppEntry>) {
        apps = list
        val installed = list.map { it.component }
        pins = prefs.launcherPins() ?: DesktopDock.select(installed, emptyList()).toSet()
        if (prefs.launcherPins() == null && installed.isNotEmpty()) prefs.saveLauncherPins(pins)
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
        val base = Element(x,y,size,size,Shaders.SOLID).apply {
            color=if(selected) SpatialStyle.selected() else if(glass) SpatialStyle.control() else floatArrayOf(.10f,.15f,.20f,.22f)
        }
        base.radius = size * .30f
        base.onClick = action
        panel.add(base)
        panel.add(Element(x, y, size * 0.5f, size * 0.5f, Shaders.IMAGE).apply { tex = text.glyph(glyph).id; z = 0.008f })
    }

    private fun buildTabs(): Unit = tabs.rebuild {
        tabs.add(Element(0f, 0f, 0.22f, 1.36f, Shaders.SOLID).apply { radius = 0.055f; color = SpatialStyle.surface(); blocks=true })
        val items = listOf(
            Triple(Glyph.APPS, "Apps") { show(Tab.APPS) },
            Triple(Glyph.ARRANGE, "Espaços") { show(Tab.WORKSPACE) },
            Triple(Glyph.ENVIRONMENT, "Mundos") { show(Tab.ENVIRONMENTS) },
            Triple(Glyph.SETTINGS, "Ajustes") { show(Tab.SETTINGS) },
            Triple(Glyph.ASSISTANT, "Chat") { show(Tab.ASSISTANT) },
            Triple(Glyph.RECENTER, "Lentes") { show(Tab.CALIBRATION) },
            Triple(Glyph.EXIT, "Sair") { host.exit() }
        )
        items.forEachIndexed { i, item ->
            val y = 0.56f - i * 0.186f
            val selected = i < items.lastIndex && i == tab.ordinal
            button(tabs, item.first, 0f, y, 0.14f, selected = selected) { item.third() }
            label(tabs, item.second, 0f, y - 0.078f, 0.027f, 600).z = 0.01f
        }
    }

    private fun show(next: Tab) {
        tab = next
        buildTabs()
        // Keep the shell at its current pose when switching tabs.
        buildHome()
    }

    fun voiceCommand(raw: String) {
        if (scanning) { toast("Conclua o mapeamento primeiro"); return }
        commandHistory.record(raw,SystemClock.uptimeMillis())
        V9VoiceSequence.parse(raw)?.let{sequence->
            val requests=sequence.map{VoiceCommand.parse(it)}
            val selected=mutableListOf<AppEntry>()
            for(request in requests.filter{it.kind==VoiceCommand.Kind.OPEN}){
                val matches=V9AppVoice.matches(request.argument,apps.map{it.label})
                if(matches.size!=1){host.commandFeedback("Sequência não iniciada. Aplicativo ausente ou ambíguo: "+request.argument);return}
                selected.add(apps[matches.single()])
            }
            val unique=selected.distinctBy{it.component}
            val newCount=unique.count{app->windows.none{!it.closed&&it.app.component==app.component}}
            if(!V9LaunchFeedback.fits(windows.size,newCount,MAX_WINDOWS)){
                host.commandFeedback("Não há espaço para todas as janelas. Libere um monitor primeiro.");return
            }
            if(newCount>0&&shell.service==null){
                host.commandFeedback("Conecte o Shizuku antes de iniciar a sequência.");return
            }
            dismissOptions()
            var restored=0
            var requested=0
            unique.forEach{app->
                val existing=windows.firstOrNull{!it.closed&&it.app.component==app.component}
                if(existing!=null){restoreWindow(existing);restored++}
                else {
                    open(app)
                    if(windows.any{!it.closed&&it.app.component==app.component})requested++
                }
            }
            val arrange=requests.last().kind==VoiceCommand.Kind.GATHER&&windows.isNotEmpty()
            if(arrange)gather()
            host.commandFeedback(V9LaunchFeedback.summary(restored,requested)+if(arrange)" Janelas organizadas." else "")
            return
        }
        V9VoiceCommand.parse(raw)?.let { action ->
            if(!v9.available){toast("Personagem indisponível");return}
            if(environment.isCamera&&action!=V9VoiceCommand.Action.HIDE&&action!=V9VoiceCommand.Action.HELP){toast("Selecione um ambiente virtual primeiro");return}
            when(action){
                V9VoiceCommand.Action.PROFILE_QUIET,V9VoiceCommand.Action.PROFILE_NATURAL,V9VoiceCommand.Action.PROFILE_ACTIVE->{
                    val profile=when(action){
                        V9VoiceCommand.Action.PROFILE_QUIET->V9ActivityProfile.QUIET
                        V9VoiceCommand.Action.PROFILE_ACTIVE->V9ActivityProfile.ACTIVE
                        else->V9ActivityProfile.NATURAL
                    }
                    prefs.mascotActivityProfile=profile.ordinal
                    host.commandFeedback("Modo "+profile.title+" ativado.")
                }
                V9VoiceCommand.Action.PRESENCE_STATUS->{
                    val activity=V9PresenceStatus.title(living.phase,living.key,living.manual,living.dancing,mascotFollow,mascotSummon!=null,living.recoveringEnergy)
                    val profile=V9ActivityProfile.from(prefs.mascotActivityProfile)
                    host.commandFeedback("Atividade: $activity. Energia virtual: ${living.disposition.energy.toInt()}%. Perfil: ${profile.title}.")
                }
                V9VoiceCommand.Action.FOLLOW_LEFT,V9VoiceCommand.Action.FOLLOW_RIGHT,V9VoiceCommand.Action.FOLLOW_AUTO->{
                    val side=when(action){
                        V9VoiceCommand.Action.FOLLOW_LEFT->V9CompanionFollow.Side.LEFT
                        V9VoiceCommand.Action.FOLLOW_RIGHT->V9CompanionFollow.Side.RIGHT
                        else->V9CompanionFollow.Side.AUTO
                    }
                    prefs.mascotFollowSidePreference=side.ordinal
                    summonMascot(true)
                    toast("Minerva · "+side.title)
                }
                V9VoiceCommand.Action.FOLLOW_CLOSE,V9VoiceCommand.Action.FOLLOW_NORMAL,V9VoiceCommand.Action.FOLLOW_FAR->{
                    val spacing=when(action){
                        V9VoiceCommand.Action.FOLLOW_CLOSE->V9CompanionFollow.Distance.CLOSE
                        V9VoiceCommand.Action.FOLLOW_FAR->V9CompanionFollow.Distance.FAR
                        else->V9CompanionFollow.Distance.NORMAL
                    }
                    prefs.mascotFollowDistance=spacing.ordinal
                    summonMascot(true)
                    toast("Minerva · "+spacing.title)
                }
                V9VoiceCommand.Action.DANCE_ALL,V9VoiceCommand.Action.DANCE_FAVORITES->{
                    ensureLivingAnchor()
                    val favorites=if(action==V9VoiceCommand.Action.DANCE_FAVORITES)prefs.mascotFavorites() else null
                    if(living.startDanceLoop(livingObstacles(),favorites)){
                        mascotArrival.cancel();mascotFollow=false;mascotStay=true;mascotRestOnArrival=false;mascotSummon=null
                        prefs.mascotVisible=true;livingWelcomed=true;dismissOptions()
                        toast(if(favorites==null)"Sequência de todas as danças" else "Sequência de danças favoritas")
                    }else host.commandFeedback("Nenhuma dança disponível nessa seleção.")
                }
                V9VoiceCommand.Action.DANCE_NEXT->{
                    if(living.skipDance()){dismissOptions();toast("Próxima dança")}
                    else host.commandFeedback("Inicie uma sequência de danças primeiro.")
                }
                V9VoiceCommand.Action.MUSIC_ON->{prefs.mascotMusic=true;prefs.mascotVisible=true;ensureLivingAnchor();dismissOptions();host.commandFeedback("Dança automática ativada.")}
                V9VoiceCommand.Action.MUSIC_OFF->{prefs.mascotMusic=false;host.commandFeedback("Dança automática desativada.")}
                V9VoiceCommand.Action.COME->summonMascot(false)
                V9VoiceCommand.Action.FOLLOW->summonMascot(true)
                V9VoiceCommand.Action.STAY->{mascotFollow=false;mascotStay=true;mascotRestOnArrival=false;mascotSummon=null;mascotArrival.cancel();ensureLivingAnchor();living.resumeRoutine(livingObstacles())}
                V9VoiceCommand.Action.DANCE->{
                    val dance=listOf("rc28_pop_groove","rc28_samba","rc28_jamal").firstOrNull{it in v9.clips}
                    if(dance!=null)livingRequest(dance) else toast("Dança indisponível")
                }
                V9VoiceCommand.Action.SIT->livingRequest("sit_floor")
                V9VoiceCommand.Action.WAVE->livingRequest("wave")
                V9VoiceCommand.Action.HEART->livingRequest("heart")
                V9VoiceCommand.Action.HUG->livingRequest("hug")
                V9VoiceCommand.Action.KISS->livingRequest("kiss")
                V9VoiceCommand.Action.STOP->{mascotFollow=false;mascotStay=true;livingRequest("idle")}
                V9VoiceCommand.Action.SHOW->{prefs.mascotVisible=true;ensureLivingAnchor()}
                V9VoiceCommand.Action.HIDE->{prefs.mascotVisible=false;mascotFollow=false;mascotStay=true;mascotRestOnArrival=false;mascotSummon=null;mascotArrival.cancel()}
                V9VoiceCommand.Action.ASIDE->moveMascotAside()
                V9VoiceCommand.Action.SLOT1,V9VoiceCommand.Action.SLOT2,V9VoiceCommand.Action.SLOT3->{
                    val slot=when(action){V9VoiceCommand.Action.SLOT1->0;V9VoiceCommand.Action.SLOT2->1;else->2}
                    val saved=prefs.mascotPosition(slot)
                    if(saved==null)toast("Posição ainda não salva") else goToMascotDestination(V9Waypoints.Destination("Favorita",saved.point,saved.rest))
                }
                V9VoiceCommand.Action.HELP->{openOptions();buildMascotVoiceHelp()}
            }
            return
        }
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
                val name = V9AppVoice.name(command.argument)
                val candidates = V9AppVoice.matches(name,apps.map{it.label}).map{apps[it]}
                if(candidates.size==1){
                    val app=candidates.first()
                    val existing=windows.firstOrNull{!it.closed&&it.app.component==app.component}
                    dismissOptions()
                    if(existing!=null){restoreWindow(existing);host.commandFeedback(app.label+" recuperado.")}
                    else{open(app);if(windows.any{!it.closed&&it.app.component==app.component})host.commandFeedback("Solicitei a abertura de "+app.label+".")}
                }else if(candidates.isEmpty())toast("Aplicativo não encontrado: $name")
                else{
                    openOptions()
                    optionRows("MINERVA · Qual aplicativo?",candidates.map{app->app.label to {
                        dismissOptions()
                        val existing=windows.firstOrNull{!it.closed&&it.app.component==app.component}
                        if(existing!=null)restoreWindow(existing) else open(app)
                    }})
                }
            }
            VoiceCommand.Kind.FOCUS_MONITOR,VoiceCommand.Kind.MINIMIZE_MONITOR,VoiceCommand.Kind.RECALL_MONITOR -> {
                val slot=command.argument.toIntOrNull()
                val win=windows.firstOrNull{!it.closed&&it.monitorSlot==slot}
                if(win==null)toast("Monitor não encontrado: ${command.argument}")
                else{
                    dismissOptions()
                    when(command.kind){VoiceCommand.Kind.MINIMIZE_MONITOR->minimizeWindow(win);VoiceCommand.Kind.RECALL_MONITOR->recallMonitor(win);else->restoreWindow(win)}
                }
            }
            VoiceCommand.Kind.MINIMIZE,VoiceCommand.Kind.FOCUS_APP,VoiceCommand.Kind.RECALL_APP -> {
                val active=windows.filter{!it.closed}
                val query=command.argument
                val matches=if(query in listOf("janela","tela","janela atual","tela atual"))listOfNotNull(focused?.takeIf{!it.closed}) else V9AppVoice.matches(query,active.map{it.app.label}).map{active[it]}
                fun applyWindow(win:AppWindow){
                    dismissOptions()
                    when(command.kind){VoiceCommand.Kind.MINIMIZE->minimizeWindow(win);VoiceCommand.Kind.RECALL_APP->recallMonitor(win);else->restoreWindow(win)}
                }
                when(matches.size){
                    0->toast("Janela não encontrada: $query")
                    1->applyWindow(matches.first())
                    else->{openOptions();optionRows("MINERVA · Qual janela?",matches.map{win->("${win.monitorSlot} · ${win.app.label}") to {applyWindow(win)}})}
                }
            }
            VoiceCommand.Kind.DEVICE_STATUS,VoiceCommand.Kind.BATTERY_STATUS,VoiceCommand.Kind.HEAT_STATUS -> {
                val battery=if(thermal.batteryPercent>=0)"Bateria: ${thermal.batteryPercent}%." else "Nível de bateria indisponível."
                val heat="Temperatura da bateria: ${thermal.temperatureLabel}."
                val protection=if(thermal.level.ordinal>=2)" Proteção térmica ativa." else ""
                val ram=if(deviceMemory.known)String.format(Locale.US," RAM livre: %.1f GiB.",deviceMemory.available/1073741824.0) else " Leitura de RAM indisponível."
                host.commandFeedback(when(command.kind){
                    VoiceCommand.Kind.BATTERY_STATUS->battery
                    VoiceCommand.Kind.HEAT_STATUS->heat+protection
                    else->battery+" "+heat+protection+ram
                })
            }
            VoiceCommand.Kind.LOCATE_APP -> {
                val active=windows.filter{!it.closed}
                val matches=V9AppVoice.matches(command.argument,active.map{it.app.label}).map{active[it]}
                if(matches.isEmpty())host.commandFeedback("Não encontrei essa janela aberta.")
                else {
                    val report=matches.take(5).joinToString(". "){w->
                        "${w.app.label}, monitor ${w.monitorSlot}, "+if(w.minimized)"minimizado" else directionOf(w).label.ifEmpty{"à frente"}
                    }
                    host.commandFeedback(report)
                }
            }
            VoiceCommand.Kind.LIST_WINDOWS -> {
                val active=windows.filter{!it.closed}.sortedBy{it.monitorSlot}
                val report=if(active.isEmpty())"Nenhuma janela aberta." else active.take(8).joinToString(". "){w->"Monitor ${w.monitorSlot}: ${w.app.label}"+if(w.minimized)", minimizado" else ""}+(if(active.size>8)". E mais ${active.size-8} janelas." else "")
                host.commandFeedback(report)
            }
            VoiceCommand.Kind.FOCUS_ON -> {if(!focusMode)toggleFocusMode() else toast("Modo foco já ativo")}
            VoiceCommand.Kind.FOCUS_OFF -> {if(focusMode)toggleFocusMode() else toast("Modo foco já desativado")}
            VoiceCommand.Kind.GROUP_ON -> {if(!arcMode)toggleArcFromHead() else toast("Monitores já agrupados")}
            VoiceCommand.Kind.GROUP_OFF -> {if(arcMode)toggleArcFromHead() else toast("Monitores já separados")}
            VoiceCommand.Kind.RECALL_DOCK -> recallDock()
            VoiceCommand.Kind.RECALL_WINDOW -> recallFocused()
            VoiceCommand.Kind.HOME -> { setHome(true); show(Tab.APPS) }
            VoiceCommand.Kind.SETTINGS -> { setHome(true); show(Tab.SETTINGS) }
            VoiceCommand.Kind.ENVIRONMENTS -> { setHome(true); show(Tab.ENVIRONMENTS) }
            VoiceCommand.Kind.GATHER -> if (windows.isEmpty()) toast("Nenhuma janela aberta") else gather()
            VoiceCommand.Kind.RECENTER -> host.recenter()
            VoiceCommand.Kind.BACK -> if (focused != null && !homeVisible) onBack() else { setHome(true); show(Tab.APPS) }
            VoiceCommand.Kind.CINEMA -> withWindow { toggleCinema(it) }
            VoiceCommand.Kind.CINEMA_ON -> withWindow { if (cinema !== it) toggleCinema(it) }
            VoiceCommand.Kind.CINEMA_OFF -> { exitCinema(true); toast("Modo cinema desativado") }
            VoiceCommand.Kind.SAVE_CHECKPOINT -> saveWorkspace(3)
            VoiceCommand.Kind.RESTORE_CHECKPOINT -> {
                if(prefs.workspaceSnapshot(3)==null)host.commandFeedback("Nenhuma sessão salva. Diga: salve minha sessão.")
                else restoreWorkspace(3)
            }
            VoiceCommand.Kind.AUTOMATION -> {
                val mode=V9Automation.resolve(command.argument)
                if(mode==null){toast("Automação desconhecida");return}
                val snapshot=prefs.workspaceSnapshot(mode.slot)
                val available=apps.map{it.component}.toMutableSet()
                if(DesktopProfile.supported(android.os.Build.VERSION.SDK_INT))available.add(DesktopProfile.COMPONENT)
                if(snapshot==null){host.commandFeedback("Salve a rotina correspondente antes de usar esta automação.");return}
                if(room.active||environment.isCamera||shell.service==null||!snapshot.canRestore(available,windows.filterNot{it.closed}.map{it.app.component}.toSet())){
                    host.commandFeedback("Automação não iniciada. Verifique o ambiente, Shizuku e espaço para as janelas.");return
                }
                if(snapshot.monitors.none{!it.placement.minimized}){
                    host.commandFeedback("Salve a rotina com pelo menos uma janela visível.");return
                }
                restoreWorkspace(mode.slot)
                applyPreset(mode.preset)
                prefs.mascotActivityProfile=mode.profile.ordinal
                toast("Minerva · rotina preparada")
            }
            VoiceCommand.Kind.APP_GUIDANCE -> {
                val active=focused?.takeIf{!it.closed&&!it.minimized}
                if(active==null)host.commandFeedback("Selecione uma janela primeiro.")
                else{
                    val suggestions=V9AppAdvisor.commands(active.app.component.substringBefore('/'))
                    openOptions()
                    optionRows("MINERVA · "+active.app.label,suggestions.map{phrase->
                        phrase to {dismissOptions();host.requestVoice()}
                    }+listOf("Voltar" to {dismissOptions()}))
                    host.commandFeedback("Comandos disponíveis para "+active.app.label+".")
                }
            }
            VoiceCommand.Kind.SUGGEST_LAYOUT,VoiceCommand.Kind.SMART_LAYOUT -> {
                val visible=windows.filterNot{it.closed||it.minimized}
                val active=focused?.takeIf{it in visible}?:visible.lastOrNull()
                val suggestion=V9LayoutAdvisor.suggest(active?.app?.component?.substringBefore('/'),visible.size)
                if(suggestion==null)host.commandFeedback("Abra ou restaure uma janela primeiro.")
                else if(command.kind==VoiceCommand.Kind.SMART_LAYOUT)applyPreset(suggestion.kind)
                else {
                    openOptions()
                    optionRows("MINERVA · "+suggestion.reason,listOf(
                        ("Aplicar · "+suggestion.kind.title) to {applyPreset(suggestion.kind)},
                        "Manter organização atual" to {dismissOptions()}
                    ))
                }
            }
            VoiceCommand.Kind.APPLY_PRESET -> {
                val preset=SpatialPresets.Kind.entries.firstOrNull{it.name==command.argument}
                if(preset==null)toast("Layout não reconhecido") else applyPreset(preset)
            }
            VoiceCommand.Kind.UNDO_PRESET -> undoPreset()
            VoiceCommand.Kind.RESTORE_ROUTINE,VoiceCommand.Kind.SAVE_ROUTINE -> {
                val slot=command.argument.toIntOrNull()
                if(slot==null||slot !in 0..2){toast("Rotina inválida");return}
                val name=listOf("Trabalho","Pessoal","Produção")[slot]
                if(command.kind==VoiceCommand.Kind.SAVE_ROUTINE){
                    openOptions()
                    optionRows("MINERVA · Salvar rotina $name?",listOf(
                        "Confirmar · salvar layout atual" to {dismissOptions();saveWorkspace(slot)},
                        "Cancelar" to {dismissOptions()}
                    ))
                }else if(prefs.workspaceSnapshot(slot)==null){
                    host.commandFeedback("A rotina $name ainda não foi salva. Organize suas janelas e diga: salve a rotina $name.")
                }else restoreWorkspace(slot)
            }
            VoiceCommand.Kind.WEB_SEARCH -> {
                val browser=windows.firstOrNull{!it.closed&&it.launchReady&&ChatBrowser.allowed(it.app.component.substringBefore('/'))}
                if(browser==null)host.commandFeedback("Abra um navegador no desktop espacial primeiro.")
                else{
                    dismissOptions();restoreWindow(browser)
                    host.launchSearchIn(browser,command.argument)
                }
            }
            VoiceCommand.Kind.MEDIA_PLAY,VoiceCommand.Kind.MEDIA_PAUSE,VoiceCommand.Kind.MEDIA_NEXT,VoiceCommand.Kind.MEDIA_PREVIOUS -> host.mediaCommand(command.kind)
            VoiceCommand.Kind.VOLUME_UP -> toast("Volume: " + host.volume(1))
            VoiceCommand.Kind.VOLUME_DOWN -> toast("Volume: " + host.volume(-1))
            VoiceCommand.Kind.NEXT -> if (tab == Tab.APPS && homeVisible) goTo(page + 1) else toast("Abra o launcher primeiro")
            VoiceCommand.Kind.PREVIOUS -> if (tab == Tab.APPS && homeVisible) goTo(page - 1) else toast("Abra o launcher primeiro")
            VoiceCommand.Kind.BIGGER -> withWindow { exitCinema(true); resize(it, 0.12f); toast("Janela ampliada") }
            VoiceCommand.Kind.SMALLER -> withWindow { exitCinema(true); resize(it, -0.12f); toast("Janela reduzida") }
            VoiceCommand.Kind.NEARER -> withWindow { exitCinema(true); push(it, 1 / 1.4f) }
            VoiceCommand.Kind.FARTHER -> withWindow { exitCinema(true); push(it, 1.4f) }
            VoiceCommand.Kind.ENVIRONMENT -> {
                val id = mapOf("praia" to WorldCatalog.BEACH, "cinema" to WorldCatalog.CINEMA, "loft" to WorldCatalog.LOFT, "mundo real" to WorldCatalog.CAMERA)[command.argument]
                if (id != null) selectEnvironment(id) else toast("Ambiente não reconhecido")
            }
            VoiceCommand.Kind.HELP -> toast("Diga: abrir Chrome, aumentar janela, reunir ou ajustes")
            VoiceCommand.Kind.UNKNOWN -> toast("Comando não reconhecido. Diga: ajuda")
        }
    }

    /** Dock lives on its own panel so apps remain visible while using quick controls. */
    private fun buildDock(): Unit = dock.rebuild {
        val running = windows.sortedBy { it.monitorSlot }.map { it.app.component }
        val items = LauncherModel.dock(apps.map { it.component } + windows.filter { it.desktop }.map { it.app.component }, pins, running, limit=4)
            .mapNotNull { component -> apps.firstOrNull { it.component == component } ?: windows.firstOrNull { it.app.component == component }?.app }
        val step = SpatialStyle.DOCK_STEP
        val total = items.size + 4
        val w = total * step + 0.08f
        dock.add(Element(0f, -.005f, w, 0.255f, Shaders.SOLID).apply {
            radius = 0.058f; color = SpatialStyle.surface(); blocks=true
        })
        fun x(i: Int) = (i - (total - 1) / 2f) * step
        if(items.isNotEmpty()) dock.add(Element((x(total-4)+x(total-3))/2f,0f,.006f,.158f,Shaders.SOLID).apply { color=SpatialStyle.separator(); radius=.003f; z=.003f })
        fun dockTile(i:Int,glyph:Glyph,title:String,selected:Boolean=false,action:()->Unit) {
            val px=x(i)
            dock.add(Element(px,-.006f,SpatialStyle.DOCK_TILE_W,SpatialStyle.DOCK_TILE_H,Shaders.SOLID).apply {
                radius=.035f; color=if(selected) SpatialStyle.selected() else SpatialStyle.inset(); onClick=action
            })
            dock.add(Element(px,.032f,.073f,.073f,Shaders.IMAGE).apply { tex=text.glyph(glyph).id; z=.008f })
            label(dock,title,px,-.075f,.029f,600,6f).z=.009f
        }
        dockTile(0,Glyph.APPS,"Apps") { setHome(true); setLauncherFilter(LauncherModel.Filter.ALL) }
        items.forEachIndexed { i, app ->
            val px = x(i + 1)
            val win = windows.firstOrNull { it.app.component == app.component }
            if (app.backTex == 0) {
                app.backTex = Gl.texture(app.back)
                app.frontTex = Gl.texture(app.front)
            }
            dock.add(Element(px,-.006f,SpatialStyle.DOCK_TILE_W,SpatialStyle.DOCK_TILE_H,Shaders.SOLID).apply {
                radius = 0.035f
                color = if (win != null && win === focused && !win.minimized) SpatialStyle.selected()
                else SpatialStyle.control()
                onClick = {
                    if (win != null && !win.closed) restoreWindow(win)
                    else open(app)
                }
            })
            dock.add(Element(px, 0.027f, 0.118f, 0.118f, Shaders.IMAGE).apply {
                radius = 0.033f; tex = app.backTex; front = app.frontTex; z = 0.006f
            })
            if(win!=null) label(dock,win.monitorSlot.toString(),px+.056f,.087f,.029f,700).z=.012f
            if (win != null) dock.add(Element(px, -0.067f, if (win === focused) 0.048f else 0.024f, 0.011f, Shaders.SOLID).apply {
                radius = 0.0055f; color = if (win.minimized) floatArrayOf(0.6f, 0.65f, 0.72f, 0.65f) else floatArrayOf(0.47f, 0.88f, 1f, 1f); z = 0.008f
            })
            label(dock,app.label,px,-.092f,.028f,600,SpatialTypography.maxEm(SpatialStyle.DOCK_TILE_W-.012f,.028f)).z=.009f
        }
        dockTile(total-3,Glyph.IMMERSE,if(focusMode) "Voltar" else "Foco",focusMode) { toggleFocusMode() }
        dockTile(total-2,Glyph.ARRANGE,"Janelas") { showMonitorManager() }
        dockTile(total-1,Glyph.SETTINGS,"Central",centerOpen) { toggleControlCenter() }
        // A separate grip cannot intercept app tile clicks.
        dock.add(Element(0f,-.184f,.37f,.082f,Shaders.SOLID).apply {
            radius=.034f; color=SpatialStyle.surface(); grab=true; z=.008f
        })
        dock.add(Element(0f,-.184f,.145f,.012f,Shaders.SOLID).apply {
            radius=.006f; color=SpatialStyle.accent(); z=.014f
        })
        if (dockQuick) {
            val actions = listOf(
                Triple(Glyph.ARRANGE, "Reunir") { gather() },
                Triple(Glyph.RECENTER, "Centro") { host.recenter() },
                Triple(Glyph.APPS, "Espaços") { setHome(true); show(Tab.WORKSPACE) },
                Triple(Glyph.PLUS, "Vol +") { toast("Volume: " + host.volume(1)) },
                Triple(Glyph.CINEMA, if (arcMode) "Separar" else "Arco") { toggleArcFromHead(); dockDirty = true }
            )
            dock.add(Element(0f, 0.25f, 1.02f, 0.23f, Shaders.SOLID).apply {
                radius = 0.05f; color = SpatialStyle.surface(); blocks=true
            })
            actions.forEachIndexed { i, item ->
                val px = (i - 2) * 0.19f
                button(dock, item.first, px, 0.275f, 0.13f, selected = item.first == Glyph.CINEMA && arcMode) { item.third() }
                label(dock, item.second, px, 0.18f, 0.028f, 600).z = 0.008f
            }
        }
    }

    private fun buildHome(): Unit = home.rebuild {
        performanceLabel = null
        val title = when (tab) {
            Tab.APPS -> "Aplicativos"
            Tab.WORKSPACE -> "Espaços de trabalho"
            Tab.ENVIRONMENTS -> "Ambientes"
            Tab.SETTINGS -> "Ajustes"
            Tab.ASSISTANT -> "Conversa"
            Tab.CALIBRATION -> "Calibração óptica"
            Tab.DESKTOP -> "DeX Bridge · experimental"
        }
        // Settings already occupy the full vertical panel; keep the header clear of its controls.
        if (tab != Tab.SETTINGS && tab != Tab.APPS && tab != Tab.ASSISTANT) {
            label(home, "MINERVA  /  " + title, 0f, 0.57f, 0.046f, 650, 25f, alpha = 0.92f)
        }
        when (tab) {
            Tab.APPS -> buildApps()
            Tab.WORKSPACE -> buildWorkspace()
            Tab.ENVIRONMENTS -> buildEnvironments()
            Tab.SETTINGS -> buildSettings()
            Tab.ASSISTANT -> buildAssistant()
            Tab.CALIBRATION -> buildCalibration()
            Tab.DESKTOP -> buildDesktopLab()
        }
    }

    fun assistantSpatialContext():V9SpatialContext? {
        if(!prefs.assistantSpatialContext || environment.isCamera || prefs.environment==WorldCatalog.LOFT)return null
        return V9SpatialContext(if(prefs.environment==WorldCatalog.CINEMA)"cinema" else "beach",windows.count{!it.closed&&!it.minimized},cinema!=null,mediaActive)
    }
    fun showAssistant(question: String, answer: String, openPanel: Boolean = true) {
        assistantQuestion = question.take(240)
        assistantText = answer.take(2400)
        assistantPage = 0
        assistantTurn=-1
        if(!conversationThinking)assistantHistory.add(assistantQuestion,assistantText)
        // Speech animation follows actual TTS callbacks, not answer text.
        if (openPanel) {
            setHome(true)
            show(Tab.ASSISTANT)
        } else if (homeVisible && tab == Tab.ASSISTANT) buildHome()
        else toast("Resposta disponível no chat da Minerva")
    }

    private fun buildAssistant() {
        // Official Minerva palette: charcoal cargo, lime hair, rose skin and Brazil yellow.
        val lime=floatArrayOf(.72f,.96f,.28f,1f)
        val rose=floatArrayOf(1f,.46f,.49f,1f)
        val gold=floatArrayOf(1f,.83f,.28f,1f)
        val ink=floatArrayOf(.045f,.055f,.048f,.98f)
        val response=floatArrayOf(.095f,.125f,.085f,1f)
        val question=floatArrayOf(.19f,.095f,.115f,1f)
        val controls=floatArrayOf(.12f,.15f,.11f,1f)
        fun plate(x:Float,y:Float,w:Float,h:Float,r:Float,tint:FloatArray,z:Float=.004f,action:(()->Unit)?=null){
            home.add(Element(x,y,w,h,Shaders.SOLID).apply{radius=r;color=tint;this.z=z;blocks=action!=null;onClick=action})
        }
        fun caption(value:String,x:Float,y:Float,em:Float,tint:FloatArray,weight:Int=600,max:Float=40f,align:Float=0f){
            label(home,value,x,y,em,weight,max,align).apply{color=tint;z=.026f;blocks=false}
        }
        fun control(glyph:Glyph,name:String,x:Float,tint:FloatArray,action:()->Unit){
            plate(x,-.477f,.235f,.105f,.035f,controls,.018f,action)
            home.add(Element(x-.078f,-.477f,.043f,.043f,Shaders.IMAGE).apply{tex=text.glyph(glyph).id;color=tint;z=.027f;blocks=false})
            caption(name,x+.025f,-.477f,.026f,tint,650,8f)
        }
        val selectedTurn=assistantHistory.get(assistantTurn)
        val pages=AssistantQuestion.wrap(selectedTurn?.answer?:assistantText,42).chunked(6)
        assistantPage=assistantPage.coerceIn(0,pages.lastIndex)
        plate(0f,-.035f,1.52f,1.10f,.065f,ink,0f)
        plate(-.62f,.432f,.12f,.12f,.041f,rose)
        caption("M",-.62f,.432f,.057f,ink,750)
        caption("MINERVA",-.525f,.453f,.061f,lime,750,15f,-1f)
        caption("COMPANHEIRA ESPACIAL",-.52f,.395f,.025f,gold,600,29f,-1f)
        val chatState=when{conversationListening->"OUVINDO";conversationThinking->"PENSANDO";conversationSpeaking->"FALANDO";else->"CHAT"}
        caption(chatState,.59f,.45f,.026f,if(conversationThinking)gold else lime,700,12f)
        plate(0f,.347f,1.37f,.005f,.002f,lime)
        plate(0f,.245f,1.36f,.165f,.035f,question)
        caption("VOCÊ",-.62f,.291f,.027f,rose,750,10f,-1f)
        val q=AssistantQuestion.wrap((selectedTurn?.question?:assistantQuestion).ifBlank{"Converse comigo. Estou por aqui!"},43)
        q.take(2).forEachIndexed{i,line->caption(if(i==1&&q.size>2)line.take(40)+"…" else line,-.62f,.244f-i*.047f,.034f,floatArrayOf(1f,.92f,.94f,1f),550,44f,-1f)}
        plate(0f,-.10f,1.36f,.49f,.038f,response)
        plate(-.666f,-.10f,.012f,.40f,.006f,lime,.014f)
        caption("MINERVA",-.61f,.10f,.027f,lime,750,15f,-1f)
        pages[assistantPage].forEachIndexed { index,line ->
            caption(line,-.61f,.045f-index*.060f,.036f,floatArrayOf(.94f,.96f,.91f,1f),500,43f,-1f)
        }
        plate(-.53f,-.382f,.12f,.075f,.025f,controls,.018f){if(assistantPage>0){assistantPage--;buildHome()}}
        caption("‹",-.53f,-.382f,.043f,lime,700)
        caption("${assistantPage+1} / ${pages.size}",-.35f,-.382f,.032f,lime,600)
        plate(-.17f,-.382f,.12f,.075f,.025f,controls,.018f){if(assistantPage<pages.lastIndex){assistantPage++;buildHome()}}
        caption("›",-.17f,-.382f,.043f,lime,700)
        plate(.14f,-.382f,.105f,.075f,.025f,controls,.018f){
            if(assistantHistory.size>0){assistantTurn=if(assistantTurn<0)(assistantHistory.size-2).coerceAtLeast(0) else (assistantTurn-1).coerceAtLeast(0);assistantPage=0;buildHome()}
        }
        caption("‹",.14f,-.382f,.035f,gold,700)
        caption(if(assistantTurn<0)"RECENTE" else "${assistantTurn+1}/${assistantHistory.size}",.36f,-.382f,.025f,gold,650,12f)
        plate(.59f,-.382f,.105f,.075f,.025f,controls,.018f){if(assistantTurn>=0){assistantTurn=if(assistantTurn+1>=assistantHistory.size-1)-1 else assistantTurn+1;assistantPage=0;buildHome()}}
        caption("›",.59f,-.382f,.035f,gold,700)
        control(Glyph.SPEAKER,"Ouvir",-.49f,lime){if(assistantTurn<0)host.replayAssistant() else toast("Reprodução disponível na resposta recente") }
        control(Glyph.SILENCE,"Silenciar",-.22f,rose){host.silenceAssistant()}
        plate(.325f,-.477f,.61f,.105f,.035f,lime,.018f){host.requestAssistantVoice()}
        home.add(Element(.095f,-.477f,.046f,.046f,Shaders.IMAGE).apply{tex=text.glyph(Glyph.MIC).id;color=ink;z=.027f;blocks=false})
        caption("Conversar",.36f,-.477f,.038f,ink,750,17f)
    }

    private fun setLauncherFilter(filter: LauncherModel.Filter) {
        launcherFilter = filter
        editingPins = false
        page = 0
        if (tab != Tab.APPS) show(Tab.APPS) else buildHome()
    }

    private fun launcherChip(textValue: String, x: Float, y: Float, width: Float, active: Boolean, action: () -> Unit) {
        home.add(Element(x, y, width, 0.094f, Shaders.SOLID).apply {
            radius = 0.047f
            color = if (active) SpatialStyle.selected() else SpatialStyle.control()
            onClick = action
        })
        label(home,textValue,x,y,.035f,600,SpatialTypography.maxEm(width-.032f,.035f)).z = 0.012f
    }

    private fun buildApps() {
        home.add(Element(0f, -0.02f, 1.76f, 1.48f, Shaders.SOLID).apply {
            radius = 0.065f; color = SpatialStyle.surface()
            blocks = false
        })
        label(home, "Minerva", -0.76f, 0.60f, 0.061f, 650, 15f, align = -1f)
        launcherChip("ChatGPT", .04f, .60f, .33f, false) { openOptions(true) }
        launcherChip("Desktop", .40f, .60f, .31f, windows.any { it.desktop }) { showDesktopLab() }
        button(home,Glyph.SEARCH,.70f,.60f,.10f,glass=true) { toggleCommandPalette() }
        val running = windows.map { it.app.component }
        launcherChip("Todos", -0.57f, 0.475f, 0.30f, launcherFilter == LauncherModel.Filter.ALL) { setLauncherFilter(LauncherModel.Filter.ALL) }
        launcherChip("Favoritos", -0.19f, 0.475f, 0.38f, launcherFilter == LauncherModel.Filter.FAVORITES) { setLauncherFilter(LauncherModel.Filter.FAVORITES) }
        launcherChip("Abertos ${windows.size}", 0.22f, 0.475f, 0.38f, launcherFilter == LauncherModel.Filter.RUNNING) { setLauncherFilter(LauncherModel.Filter.RUNNING) }
        launcherChip(if (editingPins) "Concluir" else "Fixar", 0.63f, 0.475f, 0.32f, editingPins) {
            editingPins = !editingPins
            if (editingPins) { launcherFilter = LauncherModel.Filter.ALL; page = 0 }
            buildHome()
        }
        val available=apps+windows.filter { it.desktop && !it.closed }.map { it.app }
        val visible = LauncherModel.visible(available.map { it.component }, pins, running, launcherFilter)
            .mapNotNull { id -> available.firstOrNull { it.component == id } }
        if (visible.isEmpty()) {
            pageCount = 1; page = 0
            val message = when (launcherFilter) {
                LauncherModel.Filter.ALL -> "Carregando aplicativos…"
                LauncherModel.Filter.FAVORITES -> "Nenhum favorito. Use Fixar para escolher."
                LauncherModel.Filter.RUNNING -> "Nenhuma janela aberta."
            }
            label(home, message, 0f, -0.02f, 0.042f, 550, 37f)
        } else {
            val pages = visible.chunked(PER_PAGE)
            pageCount = pages.size
            page = page.coerceIn(0, pageCount - 1)
            pages[page].forEachIndexed { i,app ->
                val (gx,gy)=LauncherGrid.slot(i)
                if(app.backTex==0) { app.backTex=Gl.texture(app.back); app.frontTex=Gl.texture(app.front) }
                val win=windows.firstOrNull { !it.closed && it.app.component==app.component }
                val pinned=app.component in pins
                val state=LauncherGrid.status(pinned,editingPins,win!=null,win?.minimized==true,win===focused && win!=null)
                home.add(Element(gx,gy,LauncherGrid.WIDTH,LauncherGrid.HEIGHT,Shaders.SOLID).apply {
                    radius=.035f
                    color=if((editingPins && pinned) || (!editingPins && win!=null && win===focused && !win.minimized)) SpatialStyle.selected() else SpatialStyle.control()
                    onClick={
                        if(editingPins) {
                            pins=LauncherModel.toggle(pins,app.component)
                            prefs.saveLauncherPins(pins); dockDirty=true; buildHome()
                        } else if(win!=null && !win.closed) restoreWindow(win) else open(app)
                    }
                    onLong={ if(!editingPins && win?.desktop!=true) host.launchOnPhone(app.component) }
                })
                home.add(Element(gx,gy+.045f,.106f,.106f,Shaders.IMAGE).apply {
                    radius=.026f; tex=app.backTex; front=app.frontTex; z=.008f
                })
                label(home,app.label,gx,gy-.034f,SpatialTypography.APP_NAME,600,SpatialTypography.maxEm(.344f,SpatialTypography.APP_NAME)).z=.01f
                if(state.isNotEmpty()) label(home,state,gx,gy-.088f,SpatialTypography.APP_STATE,550,SpatialTypography.maxEm(.344f,SpatialTypography.APP_STATE),alpha=.95f).z=.01f
            }
        }
        if (pageCount > 1) {
            launcherChip("‹", -0.66f, -0.625f, 0.18f, false) { goTo(page - 1) }
            launcherChip("›", 0.66f, -0.625f, 0.18f, false) { goTo(page + 1) }
        }
        val footer = if (editingPins) "Toque nos apps para fixar ou desafixar"
            else "${visible.size} aplicativos   ·   ${page + 1} / $pageCount"
        label(home, footer, 0f, -0.625f, 0.035f, 550, 35f, alpha = 0.83f)
    }

    /** Page swaps are immediate and preserve the geometry of every card. */
    private fun goTo(target:Int) {
        val next=LauncherGrid.nextPage(page,target,pageCount)
        if(next==page) return
        if(isDown) cancelPress()
        page=next
        buildHome()
    }

    private fun confirmSaveWorkspace(slot:Int) {
        if(windows.none { !it.closed }) { toast("Abra uma janela primeiro"); return }
        if(prefs.workspaceSnapshot(slot)==null) { saveWorkspace(slot); return }
        openOptions()
        val name=listOf("Trabalho","Pessoal","Produção")[slot]
        optionRows("Substituir "+name+"?",listOf(
            "Salvar organização atual" to { dismissOptions(); saveWorkspace(slot) },
            "Manter layout anterior" to { dismissOptions() }
        ))
    }

    private fun saveWorkspace(slot:Int) {
        if(windows.none { !it.closed }) { toast("Abra uma janela primeiro"); return }
        exitCinema(true)
        val anchor=home.yaw
        val entries=windows.filterNot { it.closed }.sortedBy { it.monitorSlot }.map { w ->
            val to=FloatArray(3) { w.panel.targetPos[it]-eye[it] }
            val d=hypot(hypot(to[0],to[1]),to[2]).coerceAtLeast(.5f)
            val placement=WindowPlacement(w.app.component,angle(deg(atan2(-to[0],-to[2]))-anchor),
                deg(asin((to[1]/d).coerceIn(-1f,1f))).coerceIn(-80f,80f),d.coerceIn(.5f,12f),
                w.pixelW,w.pixelH,w.size,w.minimized)
            SavedMonitor(placement,w.monitorSlot,w.panel.targetScale,
                angle(w.panel.targetYaw-anchor),w.panel.targetPitch.coerceIn(-80f,80f),w.chatWeb)
        }
        val selected=focused?.takeIf { !it.minimized && !it.closed }?.monitorSlot ?: 0
        val snapshot=WorkspaceSnapshot(entries,selected,arcMode,angle(arcYaw-anchor),arcPitch.coerceIn(-30f,30f),arcBend,arcTilt)
        if(!snapshot.valid()) { toast("Layout fora dos limites; não foi salvo"); return }
        prefs.saveWorkspaceSnapshot(slot,snapshot)
        if(homeVisible) buildHome()
        toast((if(slot==3)"Sessão salva" else "Espaço salvo")+" · "+entries.size+" telas")
    }

    private fun applyPlacement(w: AppWindow, entry: WindowPlacement, anchor: Float) {
        w.size = entry.size
        w.preview = null
        w.setPixelSize(entry.width,entry.height)
        w.minimized = entry.minimized
        w.movedByUser = true
        place(w, anchor + entry.yaw, entry.pitch, entry.distance)
        buildWindow(w)
        dockDirty = true
    }

    private fun restoreWorkspace(slot:Int) {
        val snapshot=prefs.workspaceSnapshot(slot)
        val available=apps.map { it.component }.toMutableSet()
        if(DesktopProfile.supported(android.os.Build.VERSION.SDK_INT)) available.add(DesktopProfile.COMPONENT)
        if(snapshot==null || !snapshot.canRestore(available,windows.map { it.app.component }.toSet())) {
            toast("Layout vazio, app ausente ou limite de 3 telas"); return
        }
        if(shell.service==null) { toast("Conecte o Shizuku primeiro"); return }
        cancelPress(); dismissOptions(); exitCinema(true)
        leaveFocusMode()
        arcMode=false
        val anchor=home.yaw
        val slots=WorkspaceSlots.assign(snapshot,windows.associate { it.app.component to it.monitorSlot })
        snapshot.monitors.sortedBy { it.slot }.forEach { m ->
            val existing=windows.firstOrNull { it.app.component==m.component }
            if(existing!=null) applyPlacement(existing,m.placement,anchor)
            else if(m.component==DesktopProfile.COMPONENT) openDesktop(m.placement,anchor)
            else apps.firstOrNull { it.component==m.component }?.let { open(it,m.placement,anchor,m.chatWeb) }
            windows.firstOrNull { it.app.component==m.component }?.let { w ->
                // In tracked rooms keep wall-constrained placement instead of forcing old geometry.
                if(!room.active) {
                    w.panel.targetYaw=anchor+m.facingYaw; w.panel.targetPitch=m.facingPitch
                    w.panel.targetScale=m.scale
                }
                w.panel.settle()
            }
        }
        windows.forEach { w -> slots[w.app.component]?.let { w.monitorSlot=it }; buildWindow(w) }
        val savedComponents=snapshot.monitors.map { it.component }.toSet()
        arcMode=snapshot.arc && !room.active && windows.all { it.app.component in savedComponents }
        arcYaw=anchor+snapshot.arcYaw; arcPitch=snapshot.arcPitch
        arcBend=snapshot.arcBend; arcTilt=snapshot.arcTilt
        if(arcMode) {
            val members=snapshot.monitors.filterNot { it.placement.minimized }
            if(members.isNotEmpty()) {
                arcLayoutDistance=members.map { it.placement.distance }.average().toFloat().coerceIn(1.15f,6f)
                arcLayoutScale=members.maxOf { it.scale }
            } else resetArcDepth()
        } else { resetArcDepth(); arcBend=-1; arcTilt=0f }
        val target=windows.firstOrNull { it.monitorSlot==snapshot.focusedSlot && !it.minimized }
            ?:windows.lastOrNull { !it.minimized }
        focus(target)
        dockDirty=true
        setHome(windows.all { it.minimized } && !prefs.desktopDock)
        toast("Layout restaurado · apps existentes preservados")
    }

    fun updateMemory(snapshot:DeviceMemory) { deviceMemory=snapshot }

    fun renderStats(fps: Int, worstMs: Int, scale: Float) {
        performanceText = "${fps} FPS · pico ${worstMs} ms · ${(scale * 100).toInt()}%"
        performanceLabel?.let { element ->
            val t = text.text(performanceText, 600, 35f)
            element.tex = t.id
            element.h = 0.033f * t.height / TextPainter.PX
            element.w = element.h * t.width / t.height
        }
    }

    private fun dismissOptions() {
        stopEmotePreview()
        v9.clearThumbnails()
        options.visible = false; options.alpha = 0f
        invalidateClipboardMenu()
        clearPalette()
        optionsRows=emptyList(); optionsPage=0; optionsBack=null; optionsSelected=-1
        centerOpen=false; centerReadings.clear()
    }

    private fun unlinkArc() {
        arcMode=false
        windows.forEach { it.movedByUser=true }
        clearSnap(); dockDirty=true
    }

    private fun layoutArc() {
        if (cinema != null) return
        val visible = windows.filterNot { it.minimized || it.closed }
        if (visible.isEmpty()) return
        // Monitor identity and order remain stable when keyboard focus changes.
        val ordered = visible.sortedBy { it.monitorSlot }
        val d = arcLayoutDistance
        val placements = ArcLayout.compute(ordered.map { maxOf(it.width + .16f,.88f) },d,arcLayoutScale)
        ordered.forEachIndexed { i,w ->
            val p=w.panel; val yaw=arcYaw+placements[i].offset
            val dir=FloatArray(3)
            Panel.direction(yaw,arcPitch,dir)
            for (j in 0..2) p.targetPos[j]=eye[j]+dir[j]*d
            p.targetYaw=yaw; p.targetPitch=arcTilt; p.targetScale=placements[i].scale
            w.distance=d; w.movedByUser=true
        }
        if(arcBend>=0) {
            val dir=GroupDepth.axis(arcYaw,arcPitch)
            val anchor=viewer()+GroupMotion.Vec(dir.x*d,dir.y*d,dir.z*d)
            val poses=GroupErgonomics.curve(ordered.map { poseOf(it) },ordered.map { maxOf(it.width,.88f) },arcYaw,arcBend,anchor)
            ordered.zip(poses).forEach { (w,pose) -> applyGroupPose(w,pose,settle=false) }
        }
        dockDirty=true
    }

    private fun bringHere(w:AppWindow) {
        if (w.closed || w !in windows) { dismissOptions(); return }
        leaveFocusMode()
        dismissOptions(); exitCinema(true); arcMode=false
        w.minimized=false; focus(w); w.movedByUser=true
        place(w,optionYaw,optionPitch,optionDistance)
        setHome(false); dockDirty=true
    }

    private fun openOptions(chat:Boolean=false) {
        optionYaw=rayYaw(); optionPitch=rayPitch().coerceIn(-60f,60f)
        optionDistance=(hit?.t ?: 2f).coerceIn(1.1f,5f)
        optionTarget=windows.firstOrNull { it.panel === hit?.panel } ?: focused
        // Near, compact popup anchored to the original click, with clamped vertical pitch.
        val headYaw=deg(atan2(headNow[8],headNow[10]))
        val headPitch=deg(asin((-headNow[9]).coerceIn(-1f,1f)))
        options.yaw=headYaw+angle(optionYaw-headYaw).coerceIn(-13f,13f)
        options.pitch=(headPitch+(optionPitch-headPitch).coerceIn(-7f,7f)).coerceIn(-65f,65f)
        options.targetYaw=options.yaw; options.targetPitch=options.pitch
        if(isDown) cancelPress()
        contextWindow?.touchCancel(); contextWindow=null
        hoverWindow?.mouseHoverExit(); hoverWindow=null
        releaseKeyboard()
        options.visible=true; options.alpha=1f
        if (chat) buildChatOptions() else buildOptions()
        options.update(1f,eye)
    }

    private fun optionRows(title:String, rows:List<Pair<String,()->Unit>>, back:(()->Unit)?=null) {
        stopEmotePreview()
        v9.clearThumbnails()
        invalidateClipboardMenu()
        clearPalette()
        centerOpen=false; centerReadings.clear()
        if(!title.startsWith("MINERVA · Galeria")){mascotGallery=emptyList();v9.clearThumbnails()}
        optionsTitle=title; optionsRows=rows; optionsPage=0; optionsBack=back; optionsSelected=-1
        renderOptions()
    }

    private var mascotGallery:List<V9Clip> = emptyList()
    private data class EmoteCard(val clip:V9Clip,val button:Element,val image:Element,val still:Int)
    private val emoteCards=mutableListOf<EmoteCard>()
    private var emoteHover:String?=null
    private var emoteHoverAt=0L
    private var emotePreviewAt=0L
    private fun stopEmotePreview(){
        emoteCards.forEach{it.image.tex=it.still}
        emoteCards.clear();emoteHover=null;v9.clearPreview()
    }
    private fun updateEmotePreview(now:Long){
        if(!V9ThermalPolicy.budget(thermal.level.ordinal,deviceMemory.low).preview){
            if(emoteHover!=null){emoteCards.forEach{it.image.tex=it.still};emoteHover=null;v9.clearPreview()}
            return
        }
        if(!options.visible||!optionsTitle.startsWith("MINERVA · Galeria"))return
        val card=emoteCards.firstOrNull{it.button===hit?.element}
        if(card?.clip?.id!=emoteHover){
            emoteCards.forEach{it.image.tex=it.still}
            v9.clearPreview();emoteHover=card?.clip?.id;emoteHoverAt=now;emotePreviewAt=0L
        }
        if(card==null||now-emoteHoverAt<350||now<emotePreviewAt)return
        emotePreviewAt=now+80
        val frame=V9Preview.frame(card.clip,(now-emoteHoverAt-350).toFloat())
        val tex=v9.previewTexture(card.clip.id,frame)
        card.image.tex=if(tex!=0)tex else card.still
    }
    private fun renderOptions() {
        if(mascotGallery.isNotEmpty()&&optionsTitle.startsWith("MINERVA · Galeria")){renderMascotGallery();return}
        if(optionsTitle=="MINERVA · Roda de ações"){renderMascotWheel();return}
        val count=SpatialStyle.pages(optionsRows.size)
        optionsPage=optionsPage.coerceIn(0,count-1)
        val indices=SpatialStyle.range(optionsRows.size,optionsPage)
        val height=.92f
        options.rebuild {
            options.add(Element(0f,0f,1.18f,height,Shaders.SOLID).apply {
                radius=.065f; color=SpatialStyle.surface(); blocks=true
            })
            options.add(Element(-.53f,.35f,.012f,.095f,Shaders.SOLID).apply {
                radius=.006f; color=SpatialStyle.accent()
            })
            label(options,"MINERVA",-.485f,.402f,.024f,650,20f,align=-1f,alpha=.76f).z=.008f
            label(options,optionsTitle.removePrefix("MINERVA · "),-.485f,.335f,SpatialTypography.MENU_TITLE,650,SpatialTypography.maxEm(.87f,SpatialTypography.MENU_TITLE),align=-1f).z=.008f
            button(options,Glyph.CLOSE,.48f,.355f,.105f) { dismissOptions() }
            indices.forEachIndexed { i,index ->
                val row=optionsRows[index]
                val y=.197f-i*.112f
                options.add(Element(0f,y,1.055f,.098f,Shaders.SOLID).apply {
                    radius=.027f; color=if(index==optionsSelected) SpatialStyle.selected() else SpatialStyle.control(); onClick=row.second
                })
                val glyph=when(row.first) {
                    "Minerva · Personagem" -> Glyph.CHAT
                    "ChatGPT · abrir" -> Glyph.CHAT
                    "Trazer janela para cá" -> Glyph.RECENTER
                    "Janelas e tarefas","Organizar telas","Layout e espaços" -> Glyph.ARRANGE
                    "Buscar comandos" -> Glyph.SEARCH
                    "Tarefas recentes" -> Glyph.HISTORY
                    "Área de transferência","Produção e transferência" -> Glyph.CLIPBOARD
                    "Agrupar e mover telas","Desagrupar telas" -> Glyph.LINK
                    "Sistema e aplicativos","Configurações","Central de controle" -> Glyph.SETTINGS
                    else -> null
                }
                if(glyph!=null) options.add(Element(-.455f,y,.052f,.052f,Shaders.IMAGE).apply { tex=text.glyph(glyph).id; z=.009f; color=floatArrayOf(.72f,.86f,.94f,1f) })
                label(options,row.first,if(glyph!=null) -.400f else -.475f,y,SpatialTypography.MENU_BODY,600,SpatialTypography.maxEm(if(glyph!=null) .83f else .905f,SpatialTypography.MENU_BODY),align=-1f).z=.01f
                label(options,"›",.475f,y,.040f,500,2f,alpha=.65f).z=.01f
            }
            if(count>1) {
                button(options,Glyph.BACK,-.39f,-.392f,.095f) {
                    optionsPage=(optionsPage-1).coerceAtLeast(0); optionsSelected=-1; renderOptions()
                }
                label(options,"${optionsPage+1} / $count",0f,-.392f,.031f,600)
                button(options,Glyph.NEXT,.39f,-.392f,.095f) {
                    optionsPage=(optionsPage+1).coerceAtMost(count-1); optionsSelected=-1; renderOptions()
                }
            } else if(optionsBack==null) label(options,"Esc ou clique fora",0f,-.392f,SpatialTypography.MENU_CAPTION,550,28f,alpha=.85f)
            if(optionsBack!=null && count==1) {
                button(options,Glyph.BACK,-.39f,-.392f,.095f) { optionsBack?.invoke() }
                label(options,"Voltar",-.28f,-.392f,.03f,550,12f,align=-1f)
            }
        }
    }

    /** Five large targets arranged as a radial action selector, using the native VR pointer. */
    private fun renderMascotWheel(){
        options.rebuild {
            val lime=floatArrayOf(.72f,.96f,.28f,1f)
            val rose=floatArrayOf(1f,.46f,.49f,1f)
            val gold=floatArrayOf(1f,.83f,.28f,1f)
            val ink=floatArrayOf(.045f,.055f,.048f,.98f)
            options.add(Element(0f,0f,1.66f,1.30f,Shaders.SOLID).apply {
                radius=.23f;color=ink;blocks=true
            })
            val slots=V9Wheel.slots(optionsRows.size)
            optionsRows.forEachIndexed{i,row->
                val slot=slots[i]
                val tint=when(row.first){"Danças"->gold;"Conversar"->lime;"Gestos"->rose;else->lime}
                options.add(Element(slot.x,slot.y,.35f,.155f,Shaders.SOLID).apply{
                    radius=.045f;color=if(optionsSelected==i)tint else floatArrayOf(.13f,.17f,.11f,1f)
                    onClick=row.second
                })
                label(options,row.first,slot.x,slot.y,.030f,650,15f).apply{
                    color=if(optionsSelected==i)ink else tint;z=.012f;blocks=false
                }
            }
            options.add(Element(0f,0f,.34f,.34f,Shaders.SOLID).apply{
                radius=.17f;color=rose;onClick={dismissOptions()}
            })
            label(options,"MINERVA",0f,.025f,.036f,750,10f).apply{color=ink;z=.015f;blocks=false}
            label(options,"Fechar",0f,-.045f,.025f,600,10f).apply{color=ink;z=.015f;blocks=false}
        }
    }
    private fun openMascotWheel(){
        mascotDirect.cancel()
        openOptions()
        optionRows("MINERVA · Roda de ações",listOf(
            "Danças" to {buildMascotDanceMenu()},
            "Conversar" to {dismissOptions();host.requestAssistantVoice()},
            "Gestos" to {buildMascotGestureMenu()},
            "Poses" to {buildMascotWheelGroup("Poses"){it.mode=="poses"||it.kind=="seated"||it.category=="Românticas"}},
            "Movimento" to {buildMascotPosition()},
            "Configurações" to {buildLivingOptions()},
            "Favoritos" to {buildMascotWheelGroup("Favoritos"){it.id in prefs.mascotFavorites()}}
        ),::buildOptions)
    }
    private fun buildMascotDanceMenu(){
        optionRows("MINERVA · Danças",listOf(
            (if(living.danceSequenceActive)"Parar sequência contínua" else "Todas as danças · loop") to {
                if(living.danceSequenceActive){living.stopDanceLoop();dismissOptions()}
                else{
                    ensureLivingAnchor();prefs.mascotVisible=true;livingWelcomed=true
                    mascotFollow=false;mascotStay=true;mascotRestOnArrival=false;mascotSummon=null
                    if(living.startDanceLoop(livingObstacles())){dismissOptions();toast("Sequência contínua de danças")}
                    else toast("Nenhuma dança disponível")
                }
            },
            (if(living.danceSequenceActive)"Sequência · ${living.danceSequencePosition}/${living.danceSequenceSize}" else "Sequência · inativa") to {buildMascotDanceMenu()},
            "Próxima dança" to {if(living.skipDance()){dismissOptions();toast("Próxima dança")}else toast("Inicie uma sequência ativa primeiro")},
            "Loop das danças favoritas" to {
                ensureLivingAnchor()
                if(living.startDanceLoop(livingObstacles(),prefs.mascotFavorites())){
                    mascotArrival.cancel();mascotFollow=false;mascotStay=true;mascotRestOnArrival=false;mascotSummon=null
                    prefs.mascotVisible=true;livingWelcomed=true;dismissOptions();toast("Reproduzindo danças favoritas")
                }else toast("Marque suas danças favoritas na galeria primeiro")
            },
            "Escolher dança" to {buildMascotWheelGroup("Danças"){it.category=="Danças HD"}},
            (if(prefs.mascotMusic)"Dançar com música · ON" else "Dançar com música · OFF") to {prefs.mascotMusic=!prefs.mascotMusic;buildMascotDanceMenu()},
            "Diagnóstico da música" to {buildMascotMusicStatus()}
        ),::openMascotWheel)
    }
    private fun buildMascotGestureMenu(){
        optionRows("MINERVA · Interações",listOf(
            "Cumprimentar" to {livingRequest("wave")},
            "Carinho · coração" to {livingRequest("heart")},
            "Abraço" to {livingRequest("hug")},
            "Beijo" to {livingRequest("kiss")},
            "Outros gestos" to {buildMascotWheelGroup("Gestos"){it.category in listOf("Base","Reações","Gestos HD","Românticas")&&it.id!="idle"}}
        ),::openMascotWheel)
    }
    private fun buildMascotWheelGroup(title:String,filter:(V9Clip)->Boolean){
        mascotGallery=v9.clips.values.filter{it.kind!="bust"&&filter(it)}
        optionRows("MINERVA · Galeria $title",mascotGallery.map{c->
            c.title to {if(c.mode=="poses")buildLivingPoses(c) else livingRequest(c.id)}
        },::openMascotWheel)
    }
    private fun renderMascotGallery(){
        stopEmotePreview()
        val count=SpatialStyle.pages(mascotGallery.size)
        optionsPage=optionsPage.coerceIn(0,count-1)
        options.rebuild{
            options.add(Element(0f,0f,1.65f,1.18f,Shaders.SOLID).apply{
                radius=.08f;color=SpatialStyle.surface();blocks=true
            })
            label(options,optionsTitle.removePrefix("MINERVA · "),-.72f,.48f,.045f,650,28f,align=-1f).z=.012f
            button(options,Glyph.CLOSE,.71f,.48f,.10f){dismissOptions()}
            SpatialStyle.range(mascotGallery.size,optionsPage).forEachIndexed{i,index->
                val c=mascotGallery[index]
                val x=(i%3-1)*.49f;val y=.18f-(i/3)*.40f
                val cardButton=options.add(Element(x,y,.45f,.37f,Shaders.SOLID).apply{
                    radius=.045f;color=if(optionsSelected==index)SpatialStyle.selected() else SpatialStyle.control()
                    onClick=optionsRows[index].second
                })
                val tex=v9.thumbnail(c.id)
                if(tex!=0){
                    val image=options.add(Element(x,y+.035f,.19f,.23f,Shaders.IMAGE).apply{this.tex=tex;z=.01f;blocks=false})
                    emoteCards.add(EmoteCard(c,cardButton,image,tex))
                }
                val favorite=c.id in prefs.mascotFavorites()
                options.add(Element(x+.17f,y+.125f,.085f,.085f,Shaders.SOLID).apply{
                    radius=.025f;z=.018f;color=if(favorite)SpatialStyle.selected() else SpatialStyle.inset()
                    onClick={
                        val ids=prefs.mascotFavorites().toMutableSet()
                        if(!ids.add(c.id))ids.remove(c.id)
                        prefs.saveMascotFavorites(ids)
                        if(optionsTitle.endsWith("Favoritos"))buildMascotWheelGroup("Favoritos"){it.id in ids}
                        else renderOptions()
                    }
                })
                label(options,if(favorite)"★" else "☆",x+.17f,y+.125f,.043f,600,2f).z=.023f
                label(options,c.title,x,y-.125f,.027f,600,17f).z=.015f
            }
            button(options,Glyph.BACK,-.68f,-.50f,.09f){
                if(optionsPage>0){optionsPage--;optionsSelected=-1;renderOptions()}else openMascotWheel()
            }
            label(options,"${optionsPage+1} / $count",0f,-.50f,.029f,600)
            if(optionsPage+1<count)button(options,Glyph.NEXT,.68f,-.50f,.09f){optionsPage++;optionsSelected=-1;renderOptions()}
        }
    }

    private fun handleMenuKey(code:Int,repeat:Int) {
        if(code==KeyEvent.KEYCODE_ESCAPE) { if(repeat==0) dismissOptions(); return }
        if(centerOpen) return
        if(code==KeyEvent.KEYCODE_DPAD_LEFT && repeat==0) { optionsBack?.invoke(); return }
        if(code==KeyEvent.KEYCODE_DPAD_UP || code==KeyEvent.KEYCODE_DPAD_DOWN) {
            if(isDown) return
            val range=if(optionsTitle=="MINERVA · Roda de ações")optionsRows.indices else SpatialStyle.range(optionsRows.size,optionsPage)
            val start=if(optionsSelected<0 && range.any()) (if(code==KeyEvent.KEYCODE_DPAD_UP) range.last else range.first) else optionsSelected
            optionsSelected=if(optionsSelected<0) start else MenuNavigation.move(start,optionsRows.size,if(code==KeyEvent.KEYCODE_DPAD_UP) -1 else 1)
            optionsPage=MenuNavigation.page(optionsSelected); renderOptions(); return
        }
        if((code==KeyEvent.KEYCODE_ENTER || code==KeyEvent.KEYCODE_NUMPAD_ENTER) && repeat==0 && !isDown) {
            optionsRows.getOrNull(optionsSelected)?.second?.invoke()
        }
    }

    private fun desktopRow(action:DesktopMenu.Action):Pair<String,()->Unit> {
        val title=when(action) {
            DesktopMenu.Action.GROUP -> if(arcMode) "Desagrupar telas" else "Agrupar e mover telas"
            DesktopMenu.Action.FOCUS -> if(focusMode) "Mostrar todas as telas" else "Modo concentração"
            DesktopMenu.Action.SNAP -> "Encaixe magnético · "+if(prefs.magneticWindows) "ON" else "OFF"
            else -> action.title
        }
        return title to {
            when(action) {
                DesktopMenu.Action.MINERVA -> buildMascotOptions()
                DesktopMenu.Action.CHAT -> buildChatOptions()
                DesktopMenu.Action.BRING -> buildBringOptions()
                DesktopMenu.Action.WINDOWS -> buildMonitorManager()
                DesktopMenu.Action.SEARCH -> buildCommandPalette()
                DesktopMenu.Action.SYSTEM -> buildSystemOptions()
                DesktopMenu.Action.CENTER -> buildControlCenter()
                DesktopMenu.Action.APPS -> { dismissOptions(); setHome(true); setLauncherFilter(LauncherModel.Filter.ALL) }
                DesktopMenu.Action.SETTINGS -> { dismissOptions(); setHome(true); show(Tab.SETTINGS) }
                DesktopMenu.Action.LENSES -> { dismissOptions(); setHome(true); readingCalibration=true; show(Tab.CALIBRATION) }
                DesktopMenu.Action.PERFORMANCE -> buildPerformanceOptions()
                DesktopMenu.Action.RECENT -> buildRecentOptions()
                DesktopMenu.Action.ORGANIZE -> buildOrganizeOptions()
                DesktopMenu.Action.GROUP -> toggleArcFromHead()
                DesktopMenu.Action.FOCUS -> toggleFocusMode()
                DesktopMenu.Action.PRESETS -> buildPresetOptions()
                DesktopMenu.Action.LOCATE -> buildNavigationOptions()
                DesktopMenu.Action.LAYOUT -> buildLayoutOptions()
                DesktopMenu.Action.ERGONOMICS -> buildErgonomicsOptions()
                DesktopMenu.Action.DEPTH -> buildDepthOptions()
                DesktopMenu.Action.SNAP -> { prefs.magneticWindows=!prefs.magneticWindows; clearSnap(); buildLayoutOptions() }
                DesktopMenu.Action.SAVED -> { dismissOptions(); setHome(true); show(Tab.WORKSPACE) }
            }
        }
    }

    private fun buildOptions() {
        optionRows("MINERVA · Menu rápido",DesktopMenu.root.map(::desktopRow))
    }

    private fun buildSystemOptions() {
        optionRows("SISTEMA",DesktopMenu.system.map(::desktopRow),::buildOptions)
    }

    private fun buildOrganizeOptions() {
        optionRows("ORGANIZAR TELAS",DesktopMenu.organize.map(::desktopRow),::buildMonitorManager)
    }

    private fun buildLayoutOptions() {
        optionRows("LAYOUT E ESPAÇOS",DesktopMenu.layout(arcMode).map(::desktopRow)+("Trazer barra de apps" to { recallDock() }),::buildOrganizeOptions)
    }

    private fun buildBringOptions() {
        val rows=windows.filterNot { it.closed }.sortedBy { if(it===optionTarget) 0 else 1 }.map { w ->
            (w.app.label.take(22)+if(w.minimized) " · min." else "") to { bringHere(w) }
        }
        optionRows("Qual janela trazer?",rows,::buildOptions)
    }

    private fun buildChatOptions() {
        val rows=mutableListOf<Pair<String,()->Unit>>()
        for(slot in 1..MAX_WINDOWS) {
            val w=windows.firstOrNull { it.monitorSlot==slot && !it.closed }
            val role=ProductivityRoutes.role(slot)
            val state=if(w==null) "livre" else w.app.label.take(12)+(if(w.minimized) " · min." else "")
            rows.add(("$slot · $role · $state") to {
                if(w==null) buildChatRoutes() else if(!w.closed && w in windows) buildChatSlot(w)
                else buildChatOptions()
            })
        }
        rows.add("Abrir outra tela ChatGPT" to { buildChatRoutes() })
        rows.add("Produção e transferência" to { buildProductionTools() })
        optionRows("CHATGPT · Estação de trabalho",rows,::buildOptions)
    }

    private fun buildProductionTools() {
        optionRows("PRODUÇÃO",listOf(
            "Organizar produção em arco" to { applyPreset(SpatialPresets.Kind.PRODUCTION) },
            "Área de transferência" to { buildClipboardOptions() }
        ),::buildChatOptions)
    }

    private fun invalidateClipboardMenu() {
        clipboardRequest++
        clipboardOpen=false; clipboardBusy=false; clipboardDestination=null
    }

    fun clearClipboardSession() {
        invalidateClipboardMenu()
        clipboard.clear()
        dismissOptions()
    }

    private fun showClipboard() {
        if(scanning) return
        cancelPress(); openOptions(); buildClipboardOptions()
    }

    private fun buildClipboardOptions() {
        val rows=mutableListOf<Pair<String,()->Unit>>()
        rows.add("Importar texto do Android" to {
            if(!clipboardBusy) {
                clipboardBusy=true
                host.readClipboard(++clipboardRequest)
            }
        })
        rows.add(("Textos guardados · "+clipboard.entries().size+"/5") to { buildClipboardEntries() })
        rows.add("Limpar textos guardados" to { buildClipboardClear() })
        optionRows("TRANSFERÊNCIA · Ctrl+Alt+B",rows,::buildProductionTools)
        clipboardOpen=true
    }

    private fun buildClipboardEntries() {
        val rows=clipboard.entries().mapIndexed { index,entry ->
            ("Texto "+(index+1)+" · "+entry.text.length+" caracteres") to { buildClipboardEntry(entry.id) }
        }
        optionRows("TEXTOS · só nesta sessão",rows,::buildClipboardOptions)
        clipboardOpen=true
    }

    private fun buildClipboardEntry(id:Long) {
        val entry=clipboard.get(id) ?: return buildClipboardEntries()
        optionRows("TEXTO · "+entry.text.length+" caracteres",listOf(
            "Preparar para colar em tela" to { buildClipboardTargets(id) },
            "Copiar ao Android" to { exportClipboard(id,null) },
            "Remover texto" to { clipboard.remove(id); buildClipboardEntries() }
        ),::buildClipboardEntries)
        clipboardOpen=true
    }

    private fun buildClipboardTargets(id:Long) {
        if(clipboard.get(id)==null) return buildClipboardEntries()
        val rows=windows.filterNot { it.closed }.sortedBy { it.monitorSlot }.map { w ->
            ("${w.monitorSlot} · "+ProductivityRoutes.role(w.monitorSlot)+" · "+w.app.label.take(10)) to { exportClipboard(id,w) }
        }
        optionRows("DESTINO · depois Ctrl+V",rows,{ buildClipboardEntry(id) })
        clipboardOpen=true
    }

    private fun buildClipboardClear() {
        optionRows("Limpar memória da Minerva?",listOf(
            "Confirmar limpeza" to { clipboard.clear(); buildClipboardOptions() },
            "Cancelar" to { buildClipboardOptions() }
        ),::buildClipboardOptions)
        clipboardOpen=true
    }

    private fun exportClipboard(id:Long,destination:AppWindow?) {
        if(clipboardBusy) return
        val entry=clipboard.get(id) ?: return
        if(destination!=null && (destination.closed || destination !in windows || !destination.acceptsInput)) {
            toast("Tela ainda não está pronta"); return
        }
        clipboardBusy=true
        clipboardDestination=destination
        host.writeClipboard(++clipboardRequest,entry.text)
    }

    fun clipboardImported(request:Long,value:String?) {
        if(!clipboardOpen || !options.visible || !clipboardBusy || request!=clipboardRequest) return
        clipboardBusy=false
        if(value==null || !clipboard.add(value)) toast("Sem texto acessível ou acima de 16 mil caracteres")
        else { buildClipboardEntries(); toast("Texto guardado temporariamente") }
    }

    fun clipboardExported(request:Long,success:Boolean) {
        if(!clipboardOpen || !options.visible || !clipboardBusy || request!=clipboardRequest) return
        val destination=clipboardDestination
        clipboardBusy=false; clipboardDestination=null
        if(!success) { toast("Android não disponibilizou a cópia"); return }
        if(destination!=null && destination in windows && !destination.closed && destination.acceptsInput) {
            activateRecent(destination)
            toast("Texto preparado · clique no campo e use Ctrl+V")
        } else toast("Texto na área de transferência · use Ctrl+V")
    }

    private fun buildChatSlot(w:AppWindow) {
        if(w.closed || w !in windows) { buildChatOptions(); return }
        val rows=mutableListOf<Pair<String,()->Unit>>()
        rows.add(("Retomar · "+w.app.label.take(20)) to { activateRecent(w) })
        if(ChatBrowser.allowed(ProductivityRoutes.packageOf(w.app.component))) {
            rows.add("Abrir chatgpt.com nesta tela" to { confirmChatNavigation(w,w.app) })
        }
        if(w.desktop && w.launchReady) {
            val used=windows.filter { it!==w && !it.closed }.map { ProductivityRoutes.packageOf(it.app.component) }.toSet()
            val browser=ChatBrowser.packages.asSequence().filter { it !in used }.mapNotNull { pkg ->
                apps.firstOrNull { ProductivityRoutes.packageOf(it.component)==pkg }
            }.firstOrNull()
            if(browser!=null) rows.add("ChatGPT no DeX · experimental" to { confirmChatNavigation(w,browser) })
        }
        rows.add("Trazer à visão" to { recallMonitor(w) })
        optionRows(ProductivityRoutes.role(w.monitorSlot)+" · Monitor "+w.monitorSlot,rows,::buildChatOptions)
    }

    private fun confirmChatNavigation(w:AppWindow,app:AppEntry) {
        optionRows("Pode mudar a aba atual",listOf(
            "Confirmar abertura de chatgpt.com" to {
                if(w.closed || w !in windows || !w.launchReady || shell.service==null) toast("Tela ou Shizuku indisponível")
                else if(w.desktop && windows.any { it!==w && !it.closed && ProductivityRoutes.packageOf(it.app.component)==ProductivityRoutes.packageOf(app.component) })
                    toast("Navegador já usado em outra tela")
                else { dismissOptions(); restoreWindow(w); host.launchChatIn(w,app) }
            },
            "Cancelar · manter a conversa" to { buildChatSlot(w) }
        ),{ buildChatSlot(w) })
    }

    private fun buildChatRoutes() {
        val live=windows.filterNot { it.closed }
        val routes=ProductivityRoutes.routes(apps.map { it.component },live.map { it.app.component },MAX_WINDOWS)
        val rows=routes.map { route ->
            val app=apps.firstOrNull { it.component==route.component } ?:live.firstOrNull { it.app.component==route.component }?.app
            val label=app?.label?:ProductivityRoutes.packageOf(route.component)
            val prefix=when(route.state) {
                ProductivityRoutes.State.RESTORE -> "Retomar"
                ProductivityRoutes.State.OPEN -> "Abrir"
                ProductivityRoutes.State.FULL -> "Sem slot"
            }
            ("$prefix · "+label.take(20)) to {
                val existing=windows.firstOrNull { !it.closed && ProductivityRoutes.packageOf(it.app.component)==ProductivityRoutes.packageOf(route.component) }
                if(existing!=null) activateRecent(existing)
                else if(windows.size>=MAX_WINDOWS) toast("3 telas ocupadas; nenhuma será fechada")
                else if(app==null) toast("Aplicativo indisponível")
                else if(shell.service==null) { host.reconnect(); toast("Conecte o Shizuku e tente novamente") }
                else { dismissOptions(); open(app,chatWeb=ChatBrowser.allowed(ProductivityRoutes.packageOf(app.component))) }
            }
        }.toMutableList()
        if(rows.isEmpty()) rows.add("Instale ChatGPT ou navegador" to { toast("Use ChatGPT, Chrome, Samsung Internet, Firefox, Edge ou Brave") })
        rows.add("Voltar à estação" to { buildChatOptions() })
        optionRows("ROTAS · App ou navegador",rows)
    }

    private fun updateHeatHud(ease:Float) {
        val now=SystemClock.uptimeMillis()
        val level=thermal.level
        val state=when(level) {
            ThermalGuard.Level.COOL -> "NORMAL"
            ThermalGuard.Level.WARM -> "MORNO"
            ThermalGuard.Level.HOT -> "QUENTE"
            ThermalGuard.Level.CRITICAL -> "CRÍTICO"
        }
        if (heatRefreshAt<0L || now-heatRefreshAt>=500L) {
        heatRefreshAt=now
        val sig=thermal.temperatureLabel+"|"+thermal.batteryPercent+"|"+state+"|"+deviceMemory.low
        if(sig!=heatSignature) {
            heatSignature=sig
            heatHud.rebuild {
                heatHud.add(Element(0f,0f,.58f,.16f,Shaders.SOLID).apply {
                    radius=.045f; blocks=false
                    color=when(level) {
                        ThermalGuard.Level.COOL -> floatArrayOf(.055f,.18f,.16f,.90f)
                        ThermalGuard.Level.WARM -> floatArrayOf(.38f,.23f,.075f,.95f)
                        else -> floatArrayOf(.54f,.09f,.075f,.98f)
                    }
                })
                label(heatHud,thermal.temperatureLabel+" · "+state,0f,.033f,.034f,700,20f).z=.006f
                label(heatHud,if(deviceMemory.low) "RAM sob pressão" else "Bateria "+(if(thermal.batteryPercent<0) "--" else thermal.batteryPercent.toString()+"%"),0f,-.035f,.028f,500).z=.006f
            }
        }
        }
        val yaw=deg(atan2(headNow[8],headNow[10]))
        val pitch=deg(asin((-headNow[9]).coerceIn(-1f,1f)))
        heatHud.targetYaw=yaw-18f
        heatHud.targetPitch=(pitch+18f).coerceIn(-65f,65f)
        if (!heatHud.visible) { heatHud.yaw=heatHud.targetYaw; heatHud.pitch=heatHud.targetPitch }
        heatHud.visible=true
        heatHud.update(ease,eye)
    }

    private fun showDesktopLab() {
        setHome(true)
        show(Tab.DESKTOP)
    }

    private fun openDesktop(saved:WindowPlacement?=null,anchor:Float=home.yaw) {
        windows.firstOrNull { it.desktop }?.let { if(saved!=null) applyPlacement(it,saved,anchor) else restoreWindow(it); return }
        if (!DesktopProfile.supported(android.os.Build.VERSION.SDK_INT)) {
            toast("DeX Lab requer Android 16 ou superior"); return
        }
        if (shell.service == null) { host.reconnect(); toast("Conecte o Shizuku e tente novamente"); return }
        if (windows.size >= MAX_WINDOWS) { toast("Feche uma janela para liberar um display"); return }
        val back = android.graphics.Bitmap.createBitmap(64,64,android.graphics.Bitmap.Config.ARGB_8888)
        back.eraseColor(0xFF234960.toInt())
        val front = android.graphics.Bitmap.createBitmap(64,64,android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(front)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE0F1FF.toInt(); strokeWidth = 3f; style = android.graphics.Paint.Style.STROKE }
        canvas.drawRoundRect(10f,12f,54f,43f,5f,5f,paint)
        canvas.drawLine(32f,43f,32f,52f,paint); canvas.drawLine(21f,52f,43f,52f,paint)
        val entry = AppEntry("Desktop experimental", DesktopProfile.COMPONENT, true, back, front)
        val w = AppWindow(entry, true, shell, desktop = true)
        w.monitorSlot=MonitorSlots.next(windows.map { it.monitorSlot })
        windows.add(w); focus(w)
        if(saved==null) { buildWindow(w); arrangeNew(w) } else applyPlacement(w,saved,anchor)
        w.panel.settle()
        setHome(false); host.openWindow(w)
        toast("Tentando iniciar o desktop do sistema")
    }

    private fun buildDesktopLab() {
        val w = windows.firstOrNull { it.desktop }
        home.add(Element(0f,-0.02f,1.60f,1.15f,Shaders.GLASS).apply {
            radius = 0.08f; color = floatArrayOf(0.025f,0.05f,0.08f,0.75f)
        })
        label(home,"Monitor virtual 1920 × 1080",0f,0.37f,0.048f,700)
        label(home,"Android ${android.os.Build.VERSION.RELEASE} · API ${android.os.Build.VERSION.SDK_INT}",0f,0.25f,0.036f,500)
        label(home,if (w == null) "Nenhum monitor criado" else "Display ${w.displayId} · " + if(w.hasFrame) "imagem recebida" else "aguardando imagem",0f,0.12f,0.036f,650)
        label(home,(w?.desktopTasks ?: "Launcher Samsung não verificado").take(64),0f,0.02f,0.031f,500,42f)
        label(home,"Compatibilidade DeX depende da One UI",0f,-0.12f,0.036f,600)
        launcherChip(if(w == null) "Criar monitor" else "Abrir monitor",0f,-0.26f,0.76f,true) { openDesktop() }
        if(w != null) {
            launcherChip("Atualizar", -0.52f,-0.44f,0.32f,false) { buildHome() }
            launcherChip("Navegador", 0f,-0.44f,0.45f,false) {
                val browser = apps.firstOrNull { it.component.startsWith("com.android.chrome/") || it.component.startsWith("com.sec.android.app.sbrowser/") }
                if (browser == null) toast("Nenhum navegador compatível encontrado")
                else if (!w.launchReady) toast("Aguarde o monitor iniciar")
                else { host.launchInDesktop(w,browser); restoreWindow(w) }
            }
            launcherChip("Encerrar", 0.52f,-0.44f,0.32f,false) { close(w); buildHome() }
        } else label(home,"Sem HDMI · sem root · sem ajustes globais",0f,-0.44f,0.030f,500)
    }

    private fun buildWorkspace() {
        home.add(Element(0f, -0.02f, 1.65f, 1.16f, Shaders.GLASS).apply {
            radius = 0.10f; color = floatArrayOf(0.025f,0.045f,0.075f,0.66f); blocks = false
        })
        for (slot in 0..2) {
            val y = 0.40f - slot * 0.24f
            val snapshot = prefs.workspaceSnapshot(slot)
            label(home, listOf("Trabalho","Pessoal","Produção")[slot], -0.68f, y, 0.046f, 700, align = -1f)
            val subtitle=if(snapshot==null) "Sem layout salvo" else "${snapshot.monitors.size} telas"+if(snapshot.arc) " · arco" else " · livre"
            label(home,subtitle,-0.68f,y-.075f,.032f,500,align=-1f)
            launcherChip("Salvar",.23f,y-.035f,.30f,false) { confirmSaveWorkspace(slot) }
            launcherChip("Restaurar",.60f,y-.035f,.34f,snapshot!=null) { restoreWorkspace(slot) }
        }
        label(home, if (prefs.s24Profile) "Desempenho · S24 FE" else "Desempenho", -0.68f, -0.32f, 0.039f, 600, align = -1f)
        val mode = prefs.renderMode
        for ((i, name) in listOf("Auto", "Nitidez", "Economia").withIndex()) {
            launcherChip(name, -0.48f + 0.48f*i, -0.43f, 0.40f, i == mode) { prefs.renderMode = i; buildHome() }
        }
        performanceLabel = label(home, performanceText, 0f, -0.54f, 0.029f, 600, 35f)
    }

    private var readingCalibration=false

    private fun buildCalibration() {
        home.add(Element(0f, -0.02f, 1.55f, 1.12f, Shaders.SOLID).apply {
            radius = 0.055f; color = floatArrayOf(0.025f,0.04f,0.06f,0.96f)
        })
        launcherChip("Geometria",-.32f,.43f,.48f,!readingCalibration) { readingCalibration=false; buildHome() }
        launcherChip("Leitura",.32f,.43f,.48f,readingCalibration) { readingCalibration=true; buildHome() }
        if(readingCalibration) {
            buildReadingCalibration()
            return
        }
        // A stationary geometric reference; does not estimate the user's physical IPD.
        for (i in -5..5) {
            home.add(Element(i * 0.115f, 0.14f, 0.0025f, 0.35f, Shaders.SOLID).apply {
                color = floatArrayOf(0.65f,0.85f,0.95f, if (i == 0) 0.95f else 0.32f); z = 0.008f
            })
        }
        for (i in -2..2) {
            home.add(Element(0f, 0.14f+i*0.085f, 1.16f, 0.0025f, Shaders.SOLID).apply {
                color = floatArrayOf(0.65f,0.85f,0.95f, if (i == 0) 0.95f else 0.32f); z = 0.008f
            })
        }
        home.add(Element(0f, 0.14f, 0.025f, 0.025f, Shaders.SOLID).apply {
            radius = 0.0125f; color = floatArrayOf(1f,1f,1f,1f); z = 0.012f
        })
        fun adjust(name: String, value: String, y: Float, change: (Int) -> Unit) {
            label(home, name, -0.64f, y, 0.036f, 600, align = -1f)
            button(home, Glyph.MINUS, 0.14f, y, 0.09f, glass = true) { change(-1); host.settingsChanged(); buildHome() }
            label(home, value, 0.34f, y, 0.035f, 650)
            button(home, Glyph.PLUS, 0.56f, y, 0.09f, glass = true) { change(1); host.settingsChanged(); buildHome() }
        }
        adjust("IPD", "${prefs.ipdMm} mm", -0.12f) { prefs.ipdMm += it }
        adjust("Distância da lente", "${prefs.lensMm} mm", -0.23f) { prefs.lensMm += it }
        adjust("Distorção", "${prefs.distortion}%", -0.34f) { prefs.distortion += it*5 }
        launcherChip("Padrão", -0.34f, -0.49f, 0.36f, false) {
            prefs.ipdMm = 63; prefs.lensMm = 42; prefs.distortion = 100
            host.settingsChanged(); buildHome()
        }
        launcherChip("Centralizar", 0.34f, -0.49f, 0.44f, false) { host.recenter() }
    }

    private fun buildReadingCalibration() {
        // Real rendered glyphs of progressively smaller angular size, not an acuity test.
        label(home,"Minerva · ChatGPT · 0123456789",0f,.29f,.048f,650,40f)
        label(home,"Pesquisa, código e revisão de texto",0f,.205f,.036f,500,40f)
        label(home,"Aa Bb Cc · 0 O 1 l I · <> / {}",0f,.14f,.027f,500,40f)
        label(home,"Aa 0123 · texto pequeno",0f,.09f,.020f,500,40f)
        for((i,name) in listOf("Auto","Leitura","Suave").withIndex()) {
            launcherChip(name,-.48f+.48f*i,-.02f,.40f,prefs.visualMode==i) {
                prefs.visualMode=i; buildHome()
            }
        }
        fun adjust(name:String,value:String,y:Float,change:(Int)->Unit) {
            label(home,name,-.64f,y,.035f,600,align=-1f)
            button(home,Glyph.MINUS,.14f,y,.09f,glass=true) { change(-1); buildHome() }
            label(home,value,.34f,y,.035f,650)
            button(home,Glyph.PLUS,.56f,y,.09f,glass=true) { change(1); buildHome() }
        }
        adjust("Brilho visual","${prefs.visualBrightness}%",-.16f) { prefs.visualBrightness+=it*5 }
        adjust("Tom quente","${prefs.visualWarmth}%",-.28f) { prefs.visualWarmth+=it*5 }
        launcherChip("Restaurar visual",-.35f,-.44f,.57f,false) {
            prefs.visualMode=0; prefs.visualBrightness=100; prefs.visualWarmth=0; buildHome()
        }
        launcherChip("Centralizar",.35f,-.44f,.48f,false) { host.recenter() }
        label(home,"Ajuste apenas se confortável · somente VR",0f,-.54f,.026f,500,42f)
    }

    fun cameraUnavailable(message: String) {
        if (scanning) cancelScan(message)
        if (prefs.environment == Environment.CAMERA) {
            prefs.environment = WorldCatalog.BEACH
            immersion = 0; environment.immersion = 0f
            environment.select(WorldCatalog.BEACH)
            if (homeVisible) buildHome()
        }
        toast(message)
    }

    private fun buildEnvironments() {
        home.add(Element(0f,-.02f,1.65f,1.12f,Shaders.SOLID).apply {
            radius=.065f; color=SpatialStyle.surface(); blocks=true
        })
        fun select(id: Int) {
            prefs.environment = id
            environment.select(id)
            immersion = 0; environment.immersion = 0f
            host.settingsChanged()
            buildHome()
        }
        for ((index, id) in WorldCatalog.virtual.withIndex()) {
            val x = (index-1)*.53f
            if (thumbnails[id] == 0) thumbnails[id] = environment.thumbnail(id)
            val selected=prefs.environment==id
            home.add(Element(x,.15f,.50f,.51f,Shaders.SOLID).apply {
                radius=.043f; color=if(selected) SpatialStyle.selected() else SpatialStyle.control(); onClick={select(id)}
            })
            home.add(Element(x,.215f,.466f,.335f,Shaders.IMAGE).apply {
                radius=.027f; tex=thumbnails[id]; z=.008f
            })
            label(home,when(id){WorldCatalog.BEACH->"Praia";WorldCatalog.CINEMA->"Cinema";else->"Loft"},x,-.005f,.038f,650).z=.01f
            label(home,if(selected) "Em uso" else when(id){WorldCatalog.BEACH->"Ao ar livre";WorldCatalog.CINEMA->"Cinema";else->"Residencial"},x,-.061f,.025f,550,17f,alpha=.85f).z=.01f
        }
        launcherChip("Câmera · mundo real", 0f, -0.19f, 0.74f, prefs.environment == Environment.CAMERA) { select(Environment.CAMERA) }
        val y = -0.40f
        if (prefs.environment == Environment.CAMERA) {
            label(home, "Imersão praia", -0.63f, y, 0.040f, 600, align = -1f)
            button(home, Glyph.MINUS, 0.22f, y, 0.10f, glass = true) { setImmersion(immersion - 25); buildHome() }
            label(home, "$immersion%", 0.41f, y, 0.039f, 650)
            button(home, Glyph.PLUS, 0.62f, y, 0.10f, glass = true) { setImmersion(immersion + 25); buildHome() }
        } else {
            label(home, "Luz ambiente", -0.63f, y, 0.041f, 600, align = -1f)
            button(home, Glyph.MINUS, 0.22f, y, 0.10f, glass = true) { prefs.ambientLevel -= 10; buildHome() }
            label(home, "${prefs.ambientLevel}%", 0.41f, y, 0.039f, 650)
            button(home, Glyph.PLUS, 0.62f, y, 0.10f, glass = true) { prefs.ambientLevel += 10; buildHome() }
        }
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
        toggle("Mouse relativo (opcional)", prefs.relativeMouse) { prefs.relativeMouse = it }
        toggle("Modo óculos VR", prefs.stereo) { prefs.stereo = it }
        toggle("Menu pela palma", prefs.wristMenu) { prefs.wristMenu = it }
        toggle("Gravar vídeo (1080p)", prefs.demo) { prefs.demo = it }
        stepper("Volume", host.volume(0)) { host.volume(it) }
        stepper("Distância IPD", "${prefs.ipdMm} mm") { prefs.ipdMm += it }
        stepper("Campo de visão", "${100 * 42 / prefs.lensMm}%") { prefs.lensMm -= it * 2 }
        val testY = rowY()
        home.add(Element(0f, testY, 1.16f, 0.10f, Shaders.SOLID).apply {
            radius = 0.045f; color = floatArrayOf(0.45f, 0.29f, 0.11f, 0.78f)
            onClick = { simulateHandLoss() }
        })
        label(home, "Simular perda da mão (15 s)", 0f, testY, 0.038f, 650).z = 0.008f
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
        val wasListening=conversationListening
        conversationListening=message.isNotEmpty()&&!armed
        if(wasListening!=conversationListening)refreshAssistantChat()
        if (wakeArmed != armed) { wakeArmed = armed; buildTabs(); dockDirty = true }
        statusText = ""
        refreshStatus()
    }

    private fun refreshStatus() {
        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date())
        val hand = if (mouse.active || mousePresent) "   ·   Mouse" else if (recovery.active) "   ·   Olhar" else if (room.active && !room.tracked) "   ·   Localizando" else if (!prefs.hands) "" else if (handSeen) "   ·   Mão visível" else "   ·   Buscando mão"
        val diagnostics = if (prefs.showDiagnostics) "   ·   " + performanceText.substringBefore(" ·") else ""
        val value = "$time   ·   ${thermal.batteryPercent}%   ·   ${thermal.batteryTemp.toInt()}°C" + hand + diagnostics +
            "|v" + voiceStatus +
            "|w" + windows.size
        if (value == statusText) return
        statusText = value
        status.rebuild {
            val hasWindows = windows.isNotEmpty()
            status.add(Element(0f, if (hasWindows) 0.06f else 0f, if (prefs.showDiagnostics) 1.47f else if (mouse.active || recovery.active || prefs.hands || room.active) 1.15f else 0.74f, 0.09f, Shaders.GLASS).apply { radius = 0.045f; color = floatArrayOf(0f, 0f, 0f, 0f); blocks = false })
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

    private fun open(app: AppEntry, saved: WindowPlacement? = null, anchor: Float = home.yaw, chatWeb: Boolean = false) {
        windows.firstOrNull { it.app.component == app.component }?.let {
            if (saved != null) applyPlacement(it, saved, anchor) else restoreWindow(it)
            // Restore an existing window without navigating away from its current task.
            return
        }
        if (shell.service == null) {
            if (ShellClient.isReady()) {
                if (!chatWeb) waiting = app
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
        val window = AppWindow(app, app.landscape || chatWeb, shell, chatWeb = chatWeb)
        window.monitorSlot=MonitorSlots.next(windows.map { it.monitorSlot })
        windows.add(window)
        focus(window)
        if (saved == null) { buildWindow(window); arrangeNew(window) } else applyPlacement(window, saved, anchor)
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
    private fun footprint(w:AppWindow):SpatialAlignment.Footprint {
        val x=w.panel.targetPos[0]-eye[0];val y=w.panel.targetPos[1]-eye[1];val z=w.panel.targetPos[2]-eye[2]
        val d=hypot(hypot(x,y),z).coerceAtLeast(.5f)
        val yaw=deg(atan2(-x,-z))
        val pitch=deg(asin((y/d).coerceIn(-1f,1f)))
        // Reserve space for titlebar, lower controls and corner handle as well as content.
        return SpatialAlignment.Footprint(w.monitorSlot,yaw,pitch,d,
            SpatialAlignment.halfAngle(AdaptiveChrome.footprintWidth(w.width),w.panel.targetScale,d),
            SpatialAlignment.halfAngle(w.height+.43f,w.panel.targetScale,d))
    }

    private fun otherFootprints(w:AppWindow)=windows.filter { it!==w && !it.closed && !it.minimized }.map(::footprint)

    private fun arrangeNew(w:AppWindow) {
        if(arcMode || room.active) { arrange(); return }
        val d=2f
        val seed=SpatialAlignment.Footprint(w.monitorSlot,home.yaw,0f,d,
            SpatialAlignment.halfAngle(AdaptiveChrome.footprintWidth(w.width),1f,d),
            SpatialAlignment.halfAngle(w.height+.43f,1f,d))
        val location=SpatialAlignment.findSpace(home.yaw,seed,otherFootprints(w),prefs.workspaceLayout==1)
        place(w,location.yaw,location.pitch,d)
        dockDirty=true
    }

    private fun clearSnap() { pendingSnap=null; snapWindow=null }

    private fun previewSnap(w:AppWindow) {
        clearSnap()
        if(!prefs.magneticWindows || room.active || cinema!=null || w.minimized) return
        pendingSnap=SpatialAlignment.suggest(footprint(w),otherFootprints(w))
        if(pendingSnap!=null) snapWindow=w
    }

    private fun commitSnap(w:AppWindow) {
        if(snapWindow!==w || pendingSnap==null) { clearSnap(); return }
        // Re-evaluate at release; a neighbor may have closed or changed size.
        val snap=if(prefs.magneticWindows && !room.active && cinema==null)
            SpatialAlignment.suggest(footprint(w),otherFootprints(w)) else null
        clearSnap()
        if(snap!=null) {
            val d=footprint(w).distance
            val old=footprint(w); val p=w.panel; val scale=p.targetScale; val yaw=p.targetYaw; val pitch=p.targetPitch
            place(w,snap.yaw,snap.pitch,d)
            p.targetScale=scale; p.targetYaw=DragPlacement.windowFacing(yaw,old.yaw,snap.yaw); p.targetPitch=DragPlacement.windowPitch(pitch,old.pitch,snap.pitch)
            w.movedByUser=true
        }
    }

    private fun arrange() {
        if (arcMode) {
            if (focused !in windows || focused?.minimized==true) focus(recentMonitors.ordered(windows).firstOrNull { !it.closed && !it.minimized })
            layoutArc(); dockDirty=true; return
        }
        val center = home.yaw
        fun yawOf(w: AppWindow) = deg(atan2(-(w.panel.targetPos[0] - eye[0]), -(w.panel.targetPos[2] - eye[2])))
        val visible = windows.filterNot { it.minimized }
        val taken = visible.filter { it.movedByUser }.map(::yawOf).toMutableList()
        val offsets = WorkspaceLayout.offsets(prefs.workspaceLayout)
        for (w in visible.asReversed()) {
            if (w.movedByUser) continue
            // Prefer unoccupied directions; keep manually placed windows anchored.
            val yaw = center + (offsets.firstOrNull { o -> taken.none { abs(angle(it - center - o)) < WorkspaceLayout.clearance(prefs.workspaceLayout) } } ?: 0f)
            taken += yaw
            place(w, yaw, 0f, 2f)
        }
        if (focused !in visible) focus(recentMonitors.ordered(windows).firstOrNull { !it.closed && !it.minimized })
        dockDirty = true
    }

    private fun buildWindow(win: AppWindow): Unit = win.panel.rebuild {
        val p = win.panel
        val w = win.width
        val h = win.height
        p.add(Element(0f, -0.02f, w, h, Shaders.SHADOW).apply { radius = 0.06f; z = -0.02f; color = floatArrayOf(0f, 0f, 0f, VisualHarmony.SHADOW_ALPHA) })
        p.add(Element(0f,0f,w+.014f,h+.014f,Shaders.SOLID).apply { radius=.055f; color=SpatialStyle.control(); blocks=true })
        if (win.desktop) {
            label(p, "Desktop virtual · aguardando imagem", 0f, 0.08f, 0.043f, 650)
            label(p, "Se não abrir, volte a DeX Lab", 0f, -0.04f, 0.034f, 500)
        } else {
            p.add(Element(0f, 0.04f, 0.22f, 0.22f, Shaders.IMAGE).apply { radius = 0.11f; tex = win.app.backTex; front = win.app.frontTex })
            label(p, win.app.label, 0f, -0.14f, 0.045f, 600, 12f)
        }
        p.add(Element(0f, 0f, w, h, Shaders.IMAGE).apply { radius = 0.055f; tex = win.tex; window = win; alpha = if (win.hasFrame && win.hadContent) 1f else 0f; z = 0.001f })

        // Compact titlebar + separate controls: works on both portrait and landscape windows.
        val top = WindowChrome.titleY(h)
        val toolbarW = WindowChrome.titleWidth(w)
        p.add(Element(0f, top, toolbarW, WindowChrome.TITLE_H, Shaders.SOLID).apply {
            radius = 0.032f; color = SpatialStyle.surface()
            grab = true
        })
        p.add(Element(-toolbarW/2+.036f,top,.015f,.062f,Shaders.SOLID).apply {
            radius=.0075f; color=SpatialStyle.muted(); chromeIndicator=true; z=.008f
        })
        label(p, "${win.monitorSlot} · ${win.app.label}", -toolbarW / 2 + .065f, top, SpatialTypography.WINDOW_TITLE, 650, SpatialTypography.maxEm(toolbarW-.33f,SpatialTypography.WINDOW_TITLE), align = -1f).z = .009f
        button(p, Glyph.MINUS, toolbarW / 2 - .19f, top, WindowChrome.TITLE_BUTTON, glass = true) { minimizeWindow(win) }
        button(p, Glyph.CLOSE, toolbarW / 2 - .065f, top, WindowChrome.TITLE_BUTTON, glass = true) { close(win) }
        val chromeStart=p.elements.size
        val y = -h / 2 - 0.10f
        val controls = listOf(
            Triple(Glyph.BACK, false) { back(win) },
            Triple(if (win.desktop) Glyph.SETTINGS else Glyph.ROTATE, false) { if (win.desktop) showDesktopLab() else if (win.flip(true)) buildWindow(win) },
            Triple(Glyph.CINEMA, cinema === win) { toggleCinema(win) },
            Triple(Glyph.MINUS, false) { resize(win, -0.12f) },
            Triple(Glyph.PLUS, false) { resize(win, 0.12f) },
            Triple(Glyph.NEAR, false) { push(win, 1 / 1.4f) },
            Triple(Glyph.FAR, false) { push(win, 1.4f) }
        )
        val compact=AdaptiveChrome.compact(w)
        p.add(Element(0f,y,AdaptiveChrome.toolbarWidth(w),.14f,Shaders.SOLID).apply {
            radius=.044f; color=SpatialStyle.surface(); blocks=true
        })
        if(compact) {
            button(p,Glyph.BACK,AdaptiveChrome.compactX(0),y,.105f) { back(win) }
            button(p,Glyph.CINEMA,AdaptiveChrome.compactX(1),y,.105f,selected=cinema===win) { toggleCinema(win) }
            button(p,Glyph.SETTINGS,AdaptiveChrome.compactX(2),y,.105f) { openOptions(); buildWindowActions(win) }
        } else {
            for(x in listOf(-.075f,.185f)) p.add(Element(x,y,.005f,.079f,Shaders.SOLID).apply {
                radius=.0025f; color=SpatialStyle.separator(); z=.004f
            })
            controls.forEachIndexed { i,item ->
                button(p,item.first,WindowChrome.controlX(i),y,.105f,selected=item.second) { item.third() }
            }
        }
        // A large dedicated drag handle, outside the content and above the toolbar.
        val cx = WindowChrome.cornerX(w)
        val cy = -h / 2 + 0.022f
        p.add(Element(cx, cy, WindowChrome.CORNER_SIZE, WindowChrome.CORNER_SIZE, Shaders.SOLID).apply {
            radius = 0.038f
            color = floatArrayOf(0.10f, 0.34f, 0.49f, 0.98f)
            corner = true; hitPad = WindowChrome.CORNER_PAD; z = 0.015f
            hover = if (pressed?.panel === p && pressed?.element?.corner == true) 1f else 0f
        })
        p.add(Element(cx, cy, .079f, .079f, Shaders.IMAGE).apply {
            tex = text.glyph(Glyph.CORNER).id
            z = 0.024f
        })
        for(i in chromeStart until p.elements.size) {
            p.elements[i].secondaryChrome=true
            p.elements[i].alpha=if(win===focused || win===cinema) 1f else 0f
        }
        // Always available, even on an inactive monitor. No hit area overlaps the app or toolbar.
        p.add(Element(0f,y-.105f,.25f,.052f,Shaders.SOLID).apply {
            radius=.022f; color=SpatialStyle.surface(); grab=true; hitPad=.008f; z=.008f
        })
        p.add(Element(0f,y-.105f,.135f,.010f,Shaders.SOLID).apply {
            radius=.005f; color=SpatialStyle.muted(); z=.014f
        })
    }

    private fun buildWindowActions(win:AppWindow) {
        if(win.closed || win !in windows) { dismissOptions(); return }
        fun apply(action:()->Unit) { if(win.closed || win !in windows) { dismissOptions(); return }; dismissOptions(); action() }
        optionRows("Monitor "+win.monitorSlot+" · Ajustes",listOf(
            (if(win.desktop) "Configurar desktop" else "Girar tela") to { apply { if(win.desktop) showDesktopLab() else if(win.flip(true)) { buildWindow(win); if(arcMode && cinema==null) layoutArc() } } },
            "Diminuir tamanho" to { apply { resize(win,-.12f) } },
            "Aumentar tamanho" to { apply { resize(win,.12f) } },
            "Aproximar" to { apply { push(win,1f/1.4f) } },
            "Afastar" to { apply { push(win,1.4f) } }
        ),::buildOptions)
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
        leaveFocusMode()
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
        focus(win)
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
        leaveFocusMode()
        arcMode = false
        exitCinema(true)
        if (windows.isEmpty()) return
        val yaw = deg(atan2(headNow[8], headNow[10]))
        dockCustomized=false
        dock.targetYaw=yaw; dock.targetPitch=DragPlacement.DOCK_DEFAULT_PITCH
        for (p in listOf(home, status)) { p.yaw = yaw; p.targetYaw = yaw }
        tabs.yaw = yaw + 29f; tabs.targetYaw = tabs.yaw
        windows.filterNot { it.minimized }.forEach { it.movedByUser = false }
        arrange()
        setHome(false)
        toast(if (prefs.workspaceLayout == 0) "Workspace panorâmico" else "Workspace compacto")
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

    private fun resetArcDepth() { arcLayoutDistance=2.2f; arcLayoutScale=(2.2f/2f).pow(.85f) }

    private fun adjustGroupDepth(delta:Float):Boolean {
        if(scanning || !arcMode || cinema!=null || room.active) { toast("Agrupe as telas no ambiente virtual"); return false }
        cancelPress()
        val members=windows.filter { !it.closed && !it.minimized }
        if(members.isEmpty()) { toast("Nenhuma tela visível"); return false }
        val result=GroupDepth.move(members.map { poseOf(it) },viewer(),arcYaw,arcPitch,delta)
        if(abs(result.applied)<.001f) { toast("Limite de distância do grupo"); return false }
        members.zip(result.poses).forEach { (w,pose) -> applyGroupPose(w,pose,settle=false); w.movedByUser=true }
        arcLayoutDistance=(arcLayoutDistance+result.applied).coerceIn(1.15f,6f)
        dockDirty=true
        toast(String.format(Locale.US,"Grupo · %.1f m",result.depth))
        return true
    }

    private fun depthShortcut(near:Boolean) {
        if(scanning) return
        val w=focused?.takeIf { !it.closed && !it.minimized } ?:windows.firstOrNull { !it.closed && !it.minimized }
        if(w==null) { toast("Abra uma janela primeiro"); return }
        dismissOptions()
        if(arcMode && cinema==null) adjustGroupDepth(if(near) -GroupDepth.STEP else GroupDepth.STEP)
        else { cancelPress(); push(w,if(near) 1f/1.4f else 1.4f) }
    }

    private fun showPresetOptions() {
        if(scanning) return
        cancelPress()
        openOptions()
        buildPresetOptions()
    }

    private fun buildPresetOptions() {
        val rows=SpatialPresets.Kind.entries.map { kind -> kind.title to { applyPreset(kind) } }.toMutableList()
        if(presetUndo!=null) rows.add("Desfazer último preset" to { undoPreset() })
        optionRows("PRESETS · Ctrl+Alt+P",rows,::buildOrganizeOptions)
    }

    private fun applyPreset(kind:SpatialPresets.Kind) {
        if(scanning || room.active) { toast("Presets disponíveis nos ambientes virtuais"); return }
        val visible=windows.filterNot { it.closed || it.minimized }
        if(visible.isEmpty()) { toast("Abra ou restaure uma janela primeiro"); return }
        cancelPress(); dismissOptions(); exitCinema(true)
        presetUndo=PresetUndo(windows.filterNot { it.closed }.map { w ->
            PresetMember(w,poseOf(w),w.minimized,w.movedByUser,w.distance)
        },focused,focusMode,arcMode,arcYaw,arcPitch,arcBend,arcTilt,arcLayoutDistance,arcLayoutScale)
        val selectedSlot=SpatialPresets.preferredSlot(visible.map { it.monitorSlot },focused?.monitorSlot)
        val selected=visible.first { it.monitorSlot==selectedSlot }
        leaveFocusMode()
        focus(selected)
        setHome(false)
        when {
            kind.cinema -> toggleCinema(selected)
            kind.isolated -> {
                // Retain the layout and isolate the current monitor; recall is a separate explicit action.
                toggleFocusMode()
            }
            else -> {
                arcMode=true; arcYaw=headYawNow(); arcPitch=headPitchNow().coerceIn(-15f,15f)
                arcBend=kind.bend; arcTilt=arcPitch
                arcLayoutDistance=kind.distance; arcLayoutScale=kind.scale
                layoutArc()
            }
        }
        dockDirty=true
        toast("Preset · "+kind.title)
    }

    private fun undoPreset() {
        val before=presetUndo
        if(before==null) { toast("Nenhum preset para desfazer"); return }
        if(scanning || room.active) { toast("Volte ao ambiente virtual"); return }
        val live=windows.filterNot { it.closed }
        if(live.size!=before.members.size || before.members.any { it.window !in live || it.minimized!=it.window.minimized }) {
            presetUndo=null
            toast("As janelas mudaram; restauração cancelada")
            return
        }
        cancelPress(); dismissOptions(); exitCinema(true); leaveFocusMode()
        before.members.forEach { member ->
            applyGroupPose(member.window,member.pose,settle=false)
            member.window.movedByUser=member.moved; member.window.distance=member.distance
        }
        arcMode=before.arc; arcYaw=before.yaw; arcPitch=before.pitch
        arcBend=before.bend; arcTilt=before.tilt; arcLayoutDistance=before.radius; arcLayoutScale=before.scale
        val target=before.selected?.takeIf { it in live && !it.minimized }
            ?:live.firstOrNull { !it.minimized }
        focus(target)
        focusMode=before.focusedMode && target!=null
        presetUndo=null; dockDirty=true
        setHome(false)
        toast("Organização anterior restaurada")
    }

    private fun ergonomicMembers():List<AppWindow> {
        if(scanning || !arcMode || cinema!=null || room.active) {
            toast("Agrupe as telas no ambiente virtual"); return emptyList()
        }
        cancelPress()
        return windows.filter { !it.closed && !it.minimized }.sortedBy { it.monitorSlot }
    }

    private fun setGroupCurve(bend:Int) {
        val members=ergonomicMembers()
        if(members.isEmpty()) return
        val poses=GroupErgonomics.curve(members.map { poseOf(it) },members.map { maxOf(it.width,.88f) },arcYaw,bend)
        // Reject a preset if a member center would move behind the minimum group depth.
        val axis=GroupDepth.axis(arcYaw,arcPitch); val origin=viewer()
        if(poses.any { p -> val v=p.pos-origin; v.x*axis.x+v.y*axis.y+v.z*axis.z < GroupDepth.NEAR-.05f }) {
            toast("Afaste o grupo antes de mudar a curva"); return
        }
        arcBend=bend
        members.zip(poses).forEach { (w,p) -> applyGroupPose(w,p,settle=false); w.movedByUser=true }
        dockDirty=true
        toast(if(bend==0) "Grupo plano" else "Curva · "+bend+"° por tela")
    }

    private fun adjustGroupHeight(delta:Float) {
        val members=ergonomicMembers()
        if(members.isEmpty()) return
        val poses=GroupErgonomics.lift(members.map { poseOf(it) },viewer(),delta)
        members.zip(poses).forEach { (w,p) -> applyGroupPose(w,p,settle=false); w.movedByUser=true }
        arcPitch=SpatialNavigation.bearing(GroupErgonomics.center(poses),viewer()).pitch.coerceIn(-30f,30f)
        toast(String.format(Locale.US,"Altura · %+.0f°",arcPitch))
    }

    private fun adjustGroupTilt(delta:Float) {
        val members=ergonomicMembers()
        if(members.isEmpty()) return
        val poses=GroupErgonomics.tilt(members.map { poseOf(it) },delta)
        members.zip(poses).forEach { (w,p) -> applyGroupPose(w,p,settle=false); w.movedByUser=true }
        arcTilt=poses.map { it.pitch }.average().toFloat().coerceIn(-45f,45f)
        toast(String.format(Locale.US,"Inclinação · %+.0f°",arcTilt))
    }

    private fun buildErgonomicsOptions() {
        val rows=mutableListOf<Pair<String,()->Unit>>()
        rows.add("Curvatura · "+(if(arcBend<0) "Auto" else "$arcBend°") to { buildCurveOptions() })
        rows.add("Altura + 15 cm" to { adjustGroupHeight(GroupErgonomics.HEIGHT_STEP); buildErgonomicsOptions() })
        rows.add("Altura − 15 cm" to { adjustGroupHeight(-GroupErgonomics.HEIGHT_STEP); buildErgonomicsOptions() })
        rows.add("Inclinar + 5°" to { adjustGroupTilt(GroupErgonomics.TILT_STEP); buildErgonomicsOptions() })
        rows.add("Inclinar − 5°" to { adjustGroupTilt(-GroupErgonomics.TILT_STEP); buildErgonomicsOptions() })
        rows.add("Distância do grupo" to { buildDepthOptions() })
        rows.add("Voltar" to { buildLayoutOptions() })
        optionRows("ERGONOMIA · ${arcTilt.toInt()}°",rows)
    }

    private fun buildCurveOptions() {
        val rows=GroupErgonomics.bends.map { bend ->
            ((if(bend==arcBend) "✓ " else "")+when(bend) {
                0 -> "Plano · 0°"
                15 -> "Leve · 15°"
                30 -> "Curvo · 30°"
                else -> "Imersivo · 45°"
            }) to { setGroupCurve(bend); buildCurveOptions() }
        }
        optionRows("CURVATURA ENTRE TELAS",rows+("Voltar" to { buildErgonomicsOptions() }))
    }

    private fun buildDepthOptions() {
        val depth=GroupDepth.move(windows.filter { !it.closed && !it.minimized }.map { poseOf(it) },viewer(),arcYaw,arcPitch,0f).depth
        optionRows(if(arcMode) String.format(Locale.US,"GRUPO · %.1f m",depth) else "DISTÂNCIA",listOf(
            "Aproximar grupo · 0,3 m" to { adjustGroupDepth(-GroupDepth.STEP); buildDepthOptions() },
            "Afastar grupo · 0,3 m" to { adjustGroupDepth(GroupDepth.STEP); buildDepthOptions() },
            "Voltar" to { buildLayoutOptions() }
        ))
    }

    private fun push(win: AppWindow, factor: Float) {
        val p = win.panel
        val to = FloatArray(3) { p.targetPos[it] - eye[it] }
        val d = hypot(hypot(to[0], to[1]), to[2]).coerceAtLeast(0.1f)
        if(arcMode && cinema==null) { adjustGroupDepth(if(factor<1f) -GroupDepth.STEP else GroupDepth.STEP); return }
        arcMode = false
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
        if (arcMode && cinema == null) layoutArc()
    }

    private fun minimizeWindow(win: AppWindow) {
        if (win.closed || win.minimized) return
        if(pressed?.panel===win.panel || groupStart.any { it.window===win }) cancelPress()
        if(hoverWindow===win) { win.mouseHoverExit(); hoverWindow=null }
        if(contextWindow===win) { win.endContextMouse(); contextWindow=null }
        releaseKeyboard(win)
        if (cinema === win) exitCinema(true)
        win.minimized = true
        if (arcMode) layoutArc()
        if (focused === win) focus(recentMonitors.ordered(windows).firstOrNull { !it.closed && !it.minimized })
        if(windows.none { !it.minimized && !it.closed }) leaveFocusMode()
        dockDirty = true
        statusText = ""
        // With dock disabled, return to launcher; otherwise keep dock accessible.
        if (windows.all { it.minimized } && !prefs.desktopDock) setHome(true)
        toast("Janela minimizada. Abra pelo dock ou menu.")
    }

    private fun restoreWindow(win: AppWindow) {
        if (win.closed) return
        val wasMinimized = win.minimized
        win.minimized = false
        if (cinema != null && cinema !== win) exitCinema(true)
        focus(win)
        if (wasMinimized && arcMode) arrange()
        else if(wasMinimized && !win.movedByUser) arrangeNew(win)
        dockDirty = true
        setHome(false)
    }

    fun close(win: AppWindow) {
        if (win !in windows) return
        releaseKeyboard(win)
        if (pressed?.panel === win.panel || groupStart.any { it.window===win }) cancelPress()
        if (hoverWindow === win) { win.mouseHoverExit(); hoverWindow = null }
        if (contextWindow === win) { win.endContextMouse(); contextWindow = null }
        if (optionTarget === win) optionTarget = null
        windows.remove(win)
        recentMonitors.remove(win)
        presetUndo=null
        if(windows.none { !it.minimized && !it.closed }) leaveFocusMode()
        if (win.desktop) { Gl.delete(win.app.backTex); Gl.delete(win.app.frontTex); win.app.back.recycle(); win.app.front.recycle() }
        if (cinema === win) exitCinema(false)
        if (pressed?.element?.window === win) pressed = null
        hit = null
        win.closed = true
        host.closeWindow(win)
        win.releaseTexture()
        clearSnap()
        if(arcMode) arrange() else { if(focused !in windows) focus(recentMonitors.ordered(windows).firstOrNull { !it.closed && !it.minimized }); dockDirty=true }
        if (windows.isEmpty() || (windows.all { it.minimized } && !prefs.desktopDock)) setHome(true)
        else if (homeVisible && tab == Tab.APPS) buildHome()
    }

    fun closeAll() {
        windows.toList().forEach(::close)
    }
    fun openWindows(): List<AppWindow> = windows.toList()

    fun onDisplayRotated(displayId: Int) {
        val win = windows.firstOrNull { it.displayId == displayId } ?: return
        if (pressed?.panel === win.panel) cancelPress()
        if (!win.desktop && win.flip(false)) { buildWindow(win); if (arcMode && cinema == null) layoutArc() }
    }

    private fun back(win: AppWindow) {
        for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP))
            shell.call { it.key(win.displayId, action, KeyEvent.KEYCODE_BACK, 0) }
    }

    private fun setHome(visible: Boolean) {
        if (isDown) cancelPress()
        dismissOptions()
        homeVisible = visible || windows.isEmpty()
        if (homeVisible) {
            releaseKeyboard()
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
            if (tab != Tab.APPS) show(Tab.APPS) else buildHome()
        }
    }

    /** Physical back key: back inside an app, exit on the home view. */
    fun onBack() {
        if (options.visible) { if(optionsBack!=null && !paletteOpen && !centerOpen && SpatialStyle.pages(optionsRows.size)==1) optionsBack?.invoke() else dismissOptions(); return }
        if (scanning) return finishScan("Scan skipped")
        if(focusMode && !homeVisible) { leaveFocusMode(); return }
        val win = focused
        if (!homeVisible && win != null) back(win) else host.exit()
    }

    fun onHome() {
        if (options.visible) { dismissOptions(); return }
        if (scanning) return
        if(focusMode && !homeVisible) { leaveFocusMode(); return }
        if (windows.isNotEmpty()) setHome(!homeVisible)
    }

    fun releaseKeyboard(target:AppWindow?=null) {
        keyOwners.release(target) { w,code ->
            if(!w.closed && w.displayId>=0) shell.call { it.key(w.displayId,KeyEvent.ACTION_UP,code,0) }
        }
        // Keep consumed key identities through shell menu/focus changes until physical key-up.
    }

    fun resetKeyboardInput() { releaseKeyboard(); consumedShortcuts.clear() }

    /** Keep app typing isolated from the shell shortcuts and route up to the original display. */
    fun onKey(action:Int,code:Int,meta:Int,device:Int=0,repeat:Int=0,unicode:Int=0):Boolean {
        if(action==KeyEvent.ACTION_DOWN) mascotLastInput=SystemClock.uptimeMillis()
        val id=device to code
        if(action==KeyEvent.ACTION_UP) {
            if(consumedShortcuts.remove(id)) return true
            val win=keyOwners.up(device,code) ?: return false
            if(!win.closed && win.displayId>=0) shell.call { it.key(win.displayId,action,code,meta) }
            return true
        }
        if(action!=KeyEvent.ACTION_DOWN) return false
        if(id in consumedShortcuts && !(options.visible && repeat>0 && (code==KeyEvent.KEYCODE_DPAD_UP || code==KeyEvent.KEYCODE_DPAD_DOWN || (paletteOpen && code==KeyEvent.KEYCODE_DEL)))) return true
        val command = meta and KeyEvent.META_CTRL_ON != 0 && meta and KeyEvent.META_ALT_ON != 0
        if(paletteOpen && options.visible) {
            if(command && code==KeyEvent.KEYCODE_K && repeat==0) dismissOptions()
            else handlePaletteKey(code,meta,unicode,repeat)
            consumedShortcuts.add(id)
            return true
        }
        if(command && repeat==0 && !scanning) {
            if(isDown && code in intArrayOf(KeyEvent.KEYCODE_1,KeyEvent.KEYCODE_2,KeyEvent.KEYCODE_3,KeyEvent.KEYCODE_M,KeyEvent.KEYCODE_D,KeyEvent.KEYCODE_C,KeyEvent.KEYCODE_K,KeyEvent.KEYCODE_L,KeyEvent.KEYCODE_P,KeyEvent.KEYCODE_T,KeyEvent.KEYCODE_R,KeyEvent.KEYCODE_PAGE_UP,KeyEvent.KEYCODE_PAGE_DOWN,KeyEvent.KEYCODE_A,KeyEvent.KEYCODE_G,KeyEvent.KEYCODE_H,KeyEvent.KEYCODE_F,KeyEvent.KEYCODE_B,KeyEvent.KEYCODE_J,KeyEvent.KEYCODE_I)) cancelPress()
            val handled = when(code) {
                KeyEvent.KEYCODE_1,KeyEvent.KEYCODE_2,KeyEvent.KEYCODE_3 -> {
                    selectMonitor(code-KeyEvent.KEYCODE_1+1); true
                }
                KeyEvent.KEYCODE_M -> { showMonitorManager(); true }
                KeyEvent.KEYCODE_D -> { toggleFocusMode(); true }
                KeyEvent.KEYCODE_C -> { toggleControlCenter(); true }
                KeyEvent.KEYCODE_K -> { toggleCommandPalette(); true }
                KeyEvent.KEYCODE_B -> { showClipboard(); true }
                KeyEvent.KEYCODE_L -> { recallFocused(); true }
                KeyEvent.KEYCODE_J -> { recallDock(); true }
                KeyEvent.KEYCODE_I -> { showMascotOptions(); true }
                KeyEvent.KEYCODE_P -> { showPresetOptions(); true }
                KeyEvent.KEYCODE_T -> { showRecentOptions(); true }
                KeyEvent.KEYCODE_R -> { switchPrevious(); true }
                KeyEvent.KEYCODE_PAGE_UP -> { depthShortcut(true); true }
                KeyEvent.KEYCODE_PAGE_DOWN -> { depthShortcut(false); true }
                KeyEvent.KEYCODE_A -> { toggleArcFromHead(); true }
                KeyEvent.KEYCODE_G -> { gather(); true }
                KeyEvent.KEYCODE_H -> { setHome(!homeVisible); true }
                KeyEvent.KEYCODE_F -> { focused?.takeIf { !it.minimized }?.let { setHome(false); toggleCinema(it) }; true }
                else -> false
            }
            if(handled) { consumedShortcuts.add(id); return true }
        }
        if(options.visible) { handleMenuKey(code,repeat); consumedShortcuts.add(id); return true }
        val target=focused?.takeIf { !homeVisible && !options.visible && !it.minimized && it.launchReady && it.displayId>=0 && !it.closed }
        val win=keyOwners.down(device,code,repeat,target) ?: return false
        if(!win.closed && win.displayId>=0) shell.call { it.key(win.displayId,action,code,meta) }
        return true
    }

    private fun leaveFocusMode() {
        if(!focusMode) return
        focusMode=false
        dockDirty=true
        environment.dim=0f
    }

    private fun toggleFocusMode() {
        if(scanning) return
        cancelPress(); dismissOptions()
        if(focusMode) {
            leaveFocusMode()
            setHome(false)
            return
        }
        val w=focused?.takeIf { !it.closed && !it.minimized }
            ?:windows.firstOrNull { !it.closed && !it.minimized }
        if(w==null) { toast("Abra uma janela primeiro"); return }
        exitCinema(true)
        focus(w)
        focusMode=true
        dockDirty=true
        setHome(false)
        toast("Foco · Ctrl+Alt+D para voltar")
    }

    private fun selectMonitor(slot:Int) {
        val w=windows.firstOrNull { it.monitorSlot==slot && !it.closed }
        if(w==null) { toast("Monitor "+slot+" livre"); return }
        restoreWindow(w)
    }

    private fun toggleArcFromHead() {
        leaveFocusMode()
        dismissOptions(); exitCinema(true)
        if(windows.none { !it.minimized && !it.closed }) { toast("Abra uma janela primeiro"); return }
        if(!arcMode && room.active) { toast("Grupo disponível nos ambientes sem mapeamento"); return }
        if(arcMode) { unlinkArc() }
        else {
            resetArcDepth()
            arcBend=-1
            arcMode=true
            arcYaw=deg(atan2(headNow[8],headNow[10]))
            arcPitch=deg(asin((-headNow[9]).coerceIn(-1f,1f))).coerceIn(-30f,30f)
            arcTilt=arcPitch
            layoutArc()
        }
        setHome(false)
    }

    private fun clearPalette() {
        paletteOpen=false; paletteQuery=""; paletteIndex=0
        paletteActions=emptyList(); paletteMatches=emptyList()
        if(paletteQueryTex!=0) { Gl.delete(paletteQueryTex); paletteQueryTex=0 }
    }

    private fun toggleCommandPalette() {
        if(scanning) return
        if(paletteOpen && options.visible) { dismissOptions(); return }
        cancelPress()
        openOptions()
        buildCommandPalette()
    }

    private fun buildCommandPalette() {
        invalidateClipboardMenu()
        clearPalette()
        centerOpen=false; centerReadings.clear()
        optionsRows=emptyList(); optionsPage=0; optionsBack=null
        paletteOpen=true
        paletteActions=buildList {
            fun addCommand(id:String,title:String,keywords:String="",category:String="Sistema",run:()->Unit) {
                add(PaletteAction(CommandSearch.Item(id,title,keywords,category),run))
            }
            addCommand("center","Central de controle","ram bateria temperatura fps desempenho") { openOptions(); buildControlCenter() }
            addCommand("performance","Desempenho e RAM","memória aquisição monitores") { openOptions(); buildPerformanceOptions() }
            addCommand("diagnostic","Diagnóstico de sessão","testes mouse teclado fps estabilidade") { openOptions(); buildSessionDiagnostics() }
            addCommand("organize","Organizar telas","layout janelas grupo presets") { openOptions(); buildOrganizeOptions() }
            addCommand("dockRecall","Trazer barra de aplicativos","dock recuperar menu barra inferior") { recallDock() }
            addCommand("mascot","Mascote Minerva","personagem poses sorriso ocultar mostrar") { showMascotOptions() }
            addCommand("chat","ChatGPT · estação de trabalho","ia chat produção navegador pesquisa revisão") { openOptions(true) }
            addCommand("chatRoutes","ChatGPT · abrir outra tela","nova sessão navegador aplicativo") { openOptions(); buildChatRoutes() }
            addCommand("clipboard","Área de transferência","copiar colar texto produção clipboard") { showClipboard() }
            addCommand("focus",if(focusMode) "Sair do foco" else "Modo concentração","foco isolar monitor") { toggleFocusMode() }
            addCommand("group",if(arcMode) "Desagrupar monitores" else "Agrupar monitores","arco curvo unir mover telas") { toggleArcFromHead() }
            addCommand("monitors","Gerenciar monitores","janelas telas") { showMonitorManager() }
            addCommand("recent","Tarefas recentes","histórico alternar apps monitores multitarefa") { showRecentOptions() }
            addCommand("previous","Voltar à tarefa anterior","alternar último monitor") { switchPrevious() }
            addCommand("locate","Localizar monitores","perdido direção fora da visão navegação") { openOptions(); buildNavigationOptions() }
            addCommand("recall","Trazer monitor ativo","recuperar grupo frente visão") { recallFocused() }
            addCommand("ergonomics","Ergonomia do grupo","curvatura altura inclinação monitor panorâmico") { openOptions(); buildErgonomicsOptions() }
            addCommand("presets","Presets de trabalho","layout programação produção chatgpt leitura entretenimento") { showPresetOptions() }
            for(preset in SpatialPresets.Kind.entries) {
                addCommand("preset:"+preset.name,"Preset · "+preset.title,"layout estação", "Preset") { applyPreset(preset) }
            }
            addCommand("presetUndo","Desfazer último preset","restaurar organização anterior") { undoPreset() }
            addCommand("near","Aproximar monitores","distância profundidade perto grupo") { depthShortcut(true) }
            addCommand("far","Afastar monitores","distância profundidade longe grupo") { depthShortcut(false) }
            addCommand("gather","Reunir janelas","organizar centralizar telas") { gather() }
            addCommand("recenter","Centralizar visão","reorientar headset") { host.recenter() }
            addCommand("workspace","Espaços salvos","trabalho pessoal produção layout") { setHome(true); show(Tab.WORKSPACE) }
            addCommand("reading","Leitura e lentes","nitidez ipd calibração") { setHome(true); readingCalibration=true; show(Tab.CALIBRATION) }
            addCommand("apps","Todos os aplicativos","launcher início") { setHome(true); setLauncherFilter(LauncherModel.Filter.ALL) }
            for((mode,name) in listOf("Auto","Nitidez","Economia").withIndex()) {
                addCommand("render"+mode,"Desempenho · "+name,"perfil gpu resolução") {
                    prefs.renderMode=mode; toast("Perfil · "+name)
                }
            }
            windows.filterNot { it.closed }.sortedBy { it.monitorSlot }.forEach { w ->
                addCommand("monitor"+w.monitorSlot,"Monitor "+w.monitorSlot+" · "+w.app.label,"tela janela "+w.monitorSlot,"Monitor") {
                    selectMonitor(w.monitorSlot)
                }
            }
            apps.distinctBy { it.component }.forEach { app ->
                addCommand("app:"+app.component,app.label,app.component,"Aplicativo") { open(app) }
            }
        }
        refreshPaletteMatches()
    }

    private fun refreshPaletteMatches() {
        val byId=paletteActions.associateBy { it.item.id }
        paletteMatches=CommandSearch.search(paletteActions.map { it.item },paletteQuery).mapNotNull { byId[it.id] }
        paletteIndex=CommandSearch.select(paletteIndex,paletteMatches.size)
        renderPalette()
    }

    private fun runPalette(index:Int) {
        val action=paletteMatches.getOrNull(index)?.run ?: return
        dismissOptions()
        action()
    }

    private fun shiftPalette(delta:Int) {
        val next=CommandSearch.select(paletteIndex+delta,paletteMatches.size)
        if(next!=paletteIndex) { paletteIndex=next; renderPalette() }
    }

    private fun handlePaletteKey(code:Int,meta:Int,unicode:Int,repeat:Int) {
        if(code==KeyEvent.KEYCODE_ESCAPE) { dismissOptions(); return }
        if(code==KeyEvent.KEYCODE_DPAD_UP) { shiftPalette(-1); return }
        if(code==KeyEvent.KEYCODE_DPAD_DOWN) { shiftPalette(1); return }
        if(code==KeyEvent.KEYCODE_ENTER || code==KeyEvent.KEYCODE_NUMPAD_ENTER) {
            if(repeat==0) runPalette(paletteIndex)
            return
        }
        val ctrl=meta and KeyEvent.META_CTRL_ON !=0
        val alt=meta and KeyEvent.META_ALT_ON !=0
        val next=when {
            ctrl && code==KeyEvent.KEYCODE_A -> ""
            code==KeyEvent.KEYCODE_DEL -> CommandSearch.erase(paletteQuery)
            ctrl || alt || meta and KeyEvent.META_META_ON !=0 -> paletteQuery
            else -> CommandSearch.append(paletteQuery,unicode)
        }
        if(next!=paletteQuery) { paletteQuery=next; paletteIndex=0; refreshPaletteMatches() }
    }

    private fun renderPalette() {
        if(paletteQueryTex!=0) { Gl.delete(paletteQueryTex); paletteQueryTex=0 }
        options.rebuild {
            options.add(Element(0f,0f,1.24f,.91f,Shaders.SOLID).apply {
                radius=.05f; color=SpatialStyle.surface(); blocks=true
            })
            label(options,"MINERVA / COMANDOS",-.55f,.388f,.024f,700,22f,align=-1f,alpha=.8f)
            button(options,Glyph.CLOSE,.52f,.373f,.09f) { dismissOptions() }
            options.add(Element(0f,.267f,1.10f,.105f,Shaders.SOLID).apply {
                radius=.024f; color=SpatialStyle.control(); blocks=true
            })
            val query=if(paletteQuery.isEmpty()) "Digite para buscar…" else paletteQuery+" |"
            val tex=text.transientText(query,550,28f); paletteQueryTex=tex.id
            val h=.034f*tex.height/TextPainter.PX; val w=h*tex.width/tex.height
            options.add(Element(-.49f+w/2f,.267f,w,h,Shaders.IMAGE).apply { this.tex=tex.id; z=.01f })
            val start=CommandSearch.page(paletteIndex)*CommandSearch.PAGE
            paletteMatches.drop(start).take(CommandSearch.PAGE).forEachIndexed { i,entry ->
                val index=start+i
                val y=.13f-i*.104f
                options.add(Element(0f,y,1.10f,.092f,Shaders.SOLID).apply {
                    radius=.022f; color=if(index==paletteIndex) SpatialStyle.selected() else SpatialStyle.control()
                    onClick={ runPalette(index) }
                })
                label(options,entry.item.title,-.49f,y+.016f,.038f,600,SpatialTypography.maxEm(.98f,.038f),align=-1f).z=.01f
                label(options,entry.item.category,-.49f,y-.026f,.026f,550,SpatialTypography.maxEm(.98f,.026f),align=-1f,alpha=.88f).z=.01f
            }
            if(paletteMatches.isEmpty()) label(options,"Nenhum comando encontrado",0f,-.04f,.039f,550)
            button(options,Glyph.BACK,-.49f,-.39f,.081f) { shiftPalette(-CommandSearch.PAGE) }
            button(options,Glyph.NEXT,.49f,-.39f,.081f) { shiftPalette(CommandSearch.PAGE) }
            label(options,if(paletteMatches.isEmpty()) "0 resultados" else "${paletteIndex+1}/${paletteMatches.size} · ↑↓ Enter · Esc",0f,-.39f,.026f,550,32f)
        }
    }

    private fun toggleControlCenter() {
        if(scanning) return
        if(centerOpen && options.visible) { dismissOptions(); return }
        cancelPress()
        openOptions()
        buildControlCenter()
    }

    /** Dynamic values replace only noninteractive text textures, never the controls being pressed. */
    private fun centerReading(x:Float,y:Float,em:Float,value:()->String) {
        val current=value()
        val element=label(options,current,x,y,em,650,18f)
        element.z=.012f
        centerReadings.add(CenterReading(element,em,value,current))
    }

    private fun refreshControlCenter(now:Long) {
        if(!centerOpen || !options.visible) return
        if(centerRefreshAt>=0 && now-centerRefreshAt<1000L) return
        centerRefreshAt=now
        for(reading in centerReadings) {
            val current=reading.value()
            if(current==reading.previous) continue
            reading.previous=current
            val t=text.text(current,650,18f)
            val h=reading.em*t.height/TextPainter.PX
            reading.element.tex=t.id; reading.element.h=h
            reading.element.w=h*t.width/t.height
        }
    }

    private fun buildControlCenter(diagnostics:Boolean=false) {
        invalidateClipboardMenu()
        clearPalette()
        centerOpen=true
        centerReadings.clear(); centerRefreshAt=-1L
        optionsRows=emptyList(); optionsPage=0; optionsBack=null
        options.rebuild {
            options.add(Element(0f,0f,SpatialStyle.CENTER_W,SpatialStyle.CENTER_H,Shaders.SOLID).apply {
                radius=.065f; color=SpatialStyle.surface(); blocks=true
            })
            label(options,"MINERVA / SISTEMA",-.59f,.445f,.024f,650,22f,align=-1f,alpha=.75f)
            label(options,"Central de controle",-.59f,.382f,.047f,650,21f,align=-1f)
            button(options,Glyph.CLOSE,.56f,.40f,.10f) { dismissOptions() }
            fun action(x:Float,y:Float,name:String,selected:Boolean=false,width:Float=SpatialStyle.CENTER_TILE_W,height:Float=SpatialStyle.CENTER_TILE_H,run:()->Unit) {
                options.add(Element(x,y,width,height,Shaders.SOLID).apply {
                    radius=.026f; color=if(selected) SpatialStyle.selected() else SpatialStyle.control(); onClick=run
                })
                label(options,name,x,y,SpatialTypography.CENTER_BODY,600,SpatialTypography.maxEm(width-.036f,SpatialTypography.CENTER_BODY)).z=.01f
            }
            action(-.30f,.285f,"Ajustes rápidos",!diagnostics,height=.073f) { buildControlCenter(false) }
            action(.30f,.285f,"Estado do aparelho",diagnostics,height=.073f) { buildControlCenter(true) }
            if(!diagnostics) {
                val left=-SpatialStyle.CENTER_COL; val right=SpatialStyle.CENTER_COL
                action(left,SpatialStyle.centerRow(0),"Perfil · "+ControlCenterModel.renderMode(prefs.renderMode)) {
                    prefs.renderMode=ControlCenterModel.nextMode(prefs.renderMode); buildControlCenter()
                }
                action(right,SpatialStyle.centerRow(0),if(prefs.adaptiveMonitors) "Economia · ON" else "Economia · OFF",prefs.adaptiveMonitors) {
                    prefs.adaptiveMonitors=!prefs.adaptiveMonitors; buildControlCenter()
                }
                action(left,SpatialStyle.centerRow(1),if(focusMode) "Sair do foco" else "Modo foco",focusMode) { toggleFocusMode() }
                action(right,SpatialStyle.centerRow(1),if(arcMode) "Desagrupar telas" else "Agrupar telas",arcMode) { toggleArcFromHead() }
                action(left,SpatialStyle.centerRow(2),if(prefs.magneticWindows) "Encaixe · ON" else "Encaixe · OFF",prefs.magneticWindows) {
                    prefs.magneticWindows=!prefs.magneticWindows; clearSnap(); buildControlCenter()
                }
                action(right,SpatialStyle.centerRow(2),"Espaços salvos") { dismissOptions(); setHome(true); show(Tab.WORKSPACE) }
                options.add(Element(0f,-.202f,1.16f,.105f,Shaders.SOLID).apply { radius=.027f; color=SpatialStyle.inset() })
                action(-.46f,-.202f,"−",width=.17f,height=.083f) { host.volume(-1); buildControlCenter() }
                label(options,"Volume",-.29f,-.202f,.031f,550,10f,align=-1f)
                centerReading(.18f,-.202f,.035f) { host.volume(0) }
                action(.46f,-.202f,"+",width=.17f,height=.083f) { host.volume(1); buildControlCenter() }
                action(-.4f,-.329f,"Janelas",width=.36f,height=.09f) { buildMonitorManager() }
                action(0f,-.329f,"Lentes",width=.36f,height=.09f) { dismissOptions(); setHome(true); readingCalibration=true; show(Tab.CALIBRATION) }
                action(.4f,-.329f,"Comandos",width=.36f,height=.09f) { buildCommandPalette() }
            } else {
                fun tile(x:Float,y:Float,title:String,value:()->String) {
                    options.add(Element(x,y,.56f,.105f,Shaders.SOLID).apply {
                        radius=.026f; color=SpatialStyle.inset()
                    })
                    label(options,title,x,y+.028f,.025f,500,18f,alpha=.8f).z=.01f
                    centerReading(x,y-.020f,.030f,value)
                }
                tile(-.30f,.18f,"Temperatura da bateria") { thermal.temperatureLabel }
                tile(.30f,.18f,"Carga") { ControlCenterModel.battery(thermal.batteryPercent) }
                tile(-.30f,.06f,"Estado térmico") { ControlCenterModel.thermal(thermal.level.ordinal) }
                tile(.30f,.06f,"RAM livre / total") { ControlCenterModel.memory(deviceMemory) }
                tile(-.30f,-.06f,"Compositor") { performanceText.substringBefore(" ·") }
                tile(.30f,-.06f,"Shizuku") { if(shell.service!=null) "Conectado" else "Desconectado" }
                action(0f,-.21f,"Desempenho e RAM",width=1.16f) { buildPerformanceOptions() }
                action(0f,-.329f,"Diagnóstico da sessão",width=1.16f,height=.09f) { buildSessionDiagnostics() }
            }
            centerReading(0f,-.447f,.025f) {
                val mouseState=if(mousePresent || mouse.active) "Mouse ativo" else "Sem mouse"
                val n=windows.count { !it.closed }
                "$mouseState · $n/3 telas · ${thermal.temperatureLabel}"
            }
        }
    }

    private fun viewer()=GroupMotion.Vec(eye[0],eye[1],eye[2])
    private fun headYawNow()=deg(atan2(headNow[8],headNow[10]))
    private fun headPitchNow()=deg(asin((-headNow[9]).coerceIn(-1f,1f)))
    private fun poseOf(w:AppWindow,rendered:Boolean=false):GroupMotion.Pose {
        val p=w.panel
        val v=if(rendered) p.pos else p.targetPos
        return GroupMotion.Pose(GroupMotion.Vec(v[0],v[1],v[2]),
            if(rendered) p.yaw else p.targetYaw,if(rendered) p.pitch else p.targetPitch,
            if(rendered) p.scale else p.targetScale)
    }

    private fun directionOf(w:AppWindow):SpatialNavigation.Direction {
        val b=SpatialNavigation.bearing(poseOf(w,true).pos,viewer())
        return SpatialNavigation.direction(b.yaw,b.pitch,headYawNow(),headPitchNow())
    }

    private fun mascotReact(pose:Int,duration:Long=0L) {
        playingClip=null; mascotAutomaticClip=false; mascotUntil=0L
        if(mascotTextures.isEmpty()) {
            if(animationTextures.isNotEmpty()) showAnimationFrame(0)
            return
        }
        mascotPose=pose.coerceIn(0,MinervaMascot.COUNT-1)
        mascotUntil=if(duration>0L) SystemClock.uptimeMillis()+duration else 0L
        mascot.elements.clear()
        mascot.add(Element(0f,0f,MascotWorld.HEIGHT*MinervaMascot.WIDTH/MinervaMascot.HEIGHT,MascotWorld.HEIGHT,Shaders.IMAGE).apply {
            tex=mascotTextures[mascotPose]; blocks=false
        })
    }

    private fun showAnimationFrame(frame:Int) {
        val tex=animationTextures.getOrNull(frame) ?: return
        val element=mascot.elements.firstOrNull()
        val w=MascotWorld.HEIGHT*MascotMotion.WIDTH/MascotMotion.HEIGHT
        if(element!=null) { element.tex=tex; element.w=w; element.h=MascotWorld.HEIGHT }
        else mascot.add(Element(0f,0f,w,MascotWorld.HEIGHT,Shaders.IMAGE).apply { this.tex=tex;blocks=false })
    }
    private fun playMascot(clip:MascotMotion.Clip,automatic:Boolean=false) {
        if(!MascotAnimationAtlas.supports(mascotContext,clip)) { toast("Importe a biblioteca correspondente");return }
        if(loadedClip!=clip || animationTextures.isEmpty()) {
            val next=MascotAnimationAtlas.textures(mascotContext,clip)
            if(next.isEmpty()) { toast("Não foi possível carregar a animação");return }
            animationTextures.forEach(Gl::delete)
            animationTextures=next; loadedClip=clip
        }
        mascotAutomaticClip=automatic; mascotManual=!automatic; mascotUntil=0L; animationElapsed=0f
        if(!automatic) mascotRoutine.defer()
        playingClip=clip; showAnimationFrame(0)
        if(clip==MascotMotion.Clip.WALK) {
            if(!mascotWorld.initialized) mascotWorld.anchor(eye,home.targetYaw,prefs.mascotLeft)
            prefs.mascotLeft=mascotWorld.x>0f
            mascotWorld.beginWalk(prefs.mascotLeft)
        }
    }
    /** Conservative clearance check against the current virtual screen extents. */
    private fun mascotPathClear():Boolean {
        if(!mascotWorld.initialized) return false
        mascotWorld.positionAt(mascotWorld.x,mascotPathA)
        mascotWorld.positionAt(if(mascotWorld.x>0f) -MascotWorld.SIDE else MascotWorld.SIDE,mascotPathB)
        return windows.none { win ->
            val p=win.panel
            if(win.closed || win.minimized || !p.visible) false else {
                val halfH=win.height*p.scale*.5f+.18f
                val vertical=p.pos[1]+halfH>mascotWorld.floor && p.pos[1]-halfH<mascotWorld.floor+MascotWorld.HEIGHT
                val a=Math.toRadians(p.yaw.toDouble())
                val c=cos(a).toFloat();val si=sin(a).toFloat()
                val ax=mascotPathA[0]-p.pos[0];val az=mascotPathA[2]-p.pos[2]
                val bx=mascotPathB[0]-p.pos[0];val bz=mascotPathB[2]-p.pos[2]
                val tilt=kotlin.math.abs(sin(Math.toRadians(p.pitch.toDouble())).toFloat())
                vertical && MascotRoutine.crosses(ax*c-az*si,ax*si+az*c,bx*c-bz*si,bx*si+bz*c,
                    win.width*p.scale*.5f+.36f,.36f+halfH*tilt)
            }
        }
    }
    private fun buildAnimationOptions() {
        optionRows("MINERVA · Animações",MascotMotion.Clip.entries.filter { MascotAnimationAtlas.supports(mascotContext,it) }.map { clip ->
            clip.title to { dismissOptions();prefs.mascotVisible=true;playMascot(clip) }
        },::buildMascotOptions)
    }
    private fun showMascotOptions() {
        if(scanning) return
        cancelPress(); openOptions(); buildMascotOptions()
    }
    private fun buildMascotOptions() {
        if(v9.available){buildLivingOptions();return}
        if(mascotTextures.isEmpty() && !animationAvailable) {
            optionRows("MINERVA · Importe a prancha",listOf("Importar na tela inicial Android" to { toast("Saia do VR e use Importar prancha da Minerva") }),::buildOptions)
            return
        }
        optionRows("MINERVA · Mascote",listOf(
            (if(prefs.mascotVisible) "Ocultar mascote" else "Mostrar mascote") to { prefs.mascotVisible=!prefs.mascotVisible; dismissOptions() },
            (if(prefs.mascotRoutine) "Rotina espontânea · ON" else "Rotina espontânea · OFF") to {
                prefs.mascotRoutine=!prefs.mascotRoutine; mascotManual=false; mascotReact(0); mascotRoutine.reset(); buildMascotOptions()
            },
            "Repouso / automático" to { mascotManual=false; mascotReact(0); mascotRoutine.reset(); dismissOptions() },
            "Animações disponíveis" to { buildAnimationOptions() },
            "Reflexão" to { mascotManual=true; mascotReact(1); dismissOptions() },
            "Sorriso" to { mascotManual=true; mascotReact(2); dismissOptions() },
            "Saudação" to { mascotManual=true; mascotReact(3); dismissOptions() },
            "Caminhar para outro lado" to { dismissOptions();playMascot(MascotMotion.Clip.WALK) },
            "Trazer Minerva para perto" to { dismissOptions();mascotReact(0);mascotWorld.anchor(eye,headYawNow(),prefs.mascotLeft) }
        ),::buildOptions)
    }

    private fun livingObstacles():List<V9Navigation.Obstacle> {
        if(!livingWorld.initialized)return emptyList()
        return windows.mapNotNull { win ->
            if(win.closed||win.minimized||!win.panel.visible)return@mapNotNull null
            val p=win.panel;val halfH=win.height*p.scale*.5f+.18f
            if(p.pos[1]+halfH<livingWorld.floor||p.pos[1]-halfH>livingWorld.floor+MascotWorld.HEIGHT)return@mapNotNull null
            val tilt=abs(sin(Math.toRadians(p.pitch.toDouble())).toFloat())
            V9Navigation.Obstacle(livingWorld.local(p.pos[0],p.pos[2]),Math.toRadians((p.yaw-livingWorld.heading).toDouble()).toFloat(),
                win.width*p.scale*.5f+.36f,.36f+halfH*tilt)
        }
    }
    private fun ensureLivingAnchor() {
        if(!mascotPreferencesLoaded){mascotPreferencesLoaded=true;refreshMascotPreferences()}
        if(!livingWorld.initialized){livingWorld.anchor(eye,home.targetYaw);living.reset(prefs.mascotLeft)}
    }
    private fun livingRequest(id:String,pose:Int=0) {
        ensureLivingAnchor();prefs.mascotVisible=true;livingWelcomed=true
        mascotArrival.cancel();mascotFollow=false;mascotStay=true
        mascotRestOnArrival=false;mascotSummon=null;mascotSummonFailures=0
        dismissOptions()
        if(!living.play(id,false,livingObstacles(),pose))toast("Trajeto ocupado ou animação indisponível")
        else {prefs.recordMascotBehavior(id);refreshMascotPreferences()}
    }
    private fun buildAmbientSound(){
        optionRows("AMBIENTE · Áudio",listOf(
            (if(prefs.ambientSound)"Som ambiental · ON" else "Som ambiental · OFF") to {prefs.ambientSound=!prefs.ambientSound;buildAmbientSound()},
            "Volume − · ${prefs.ambientSoundVolume}%" to {prefs.ambientSoundVolume=(prefs.ambientSoundVolume-10).coerceAtLeast(0);buildAmbientSound()},
            "Volume + · ${prefs.ambientSoundVolume}%" to {prefs.ambientSoundVolume=(prefs.ambientSoundVolume+10).coerceAtMost(100);buildAmbientSound()}
        ),::buildLivingOptions)
    }
    private fun buildBeachRain(){
        val labels=listOf("Sem chuva","Chuva leve","Chuva intensa")
        optionRows("AMBIENTE · Chuva",labels.mapIndexed{index,title->
            (title+if(prefs.beachRain==index)" · ATIVO" else "") to {prefs.beachRain=index;dismissOptions();toast("Praia · "+title)}
        },::buildLivingOptions)
    }
    private fun buildBeachAtmosphere(){
        optionRows("AMBIENTE · Atmosfera da praia",V9Atmosphere.values().map{mode->
            (mode.title+if(prefs.beachAtmosphere==mode.ordinal)" · ATIVO" else "") to {prefs.beachAtmosphere=mode.ordinal;dismissOptions();toast("Praia · "+mode.title)}
        },::buildLivingOptions)
    }
    private fun buildLivingOptions() {
        optionRows("MINERVA · Central da personagem",listOf(
            "Animações e poses · ${v9.clips.values.count{it.kind!="bust"}}" to {buildLivingCategories()},
            "Colocar Minerva no ambiente" to {dismissOptions();prefs.mascotVisible=true;prefs.mascotRoutine=true;ensureLivingAnchor();living.resumeRoutine(livingObstacles())},
            "Comportamento e rotina" to {buildLivingRoutine()},
            "Atmosfera da praia" to {buildBeachAtmosphere()},
            "Chuva na praia" to {buildBeachRain()},
            "Áudio ambiental" to {buildAmbientSound()},
            "Posição e distância" to {buildMascotPosition()},
            "Comandos de voz" to {buildMascotVoiceHelp()},
            (if(prefs.mascotVisible)"Ocultar Minerva" else "Mostrar Minerva") to {prefs.mascotVisible=!prefs.mascotVisible;buildLivingOptions()}
        ),::buildOptions)
    }
    private fun mascotNearTarget():V9Navigation.Point{
        val a=Math.toRadians(headYawNow().toDouble())
        return V9Navigation.bounded(livingWorld.local(eye[0]-(kotlin.math.sin(a)*1.55).toFloat(),eye[2]-(kotlin.math.cos(a)*1.55).toFloat()))
    }
    private fun mascotFollowTarget():V9Navigation.Point?{
        val viewer=livingWorld.local(eye[0],eye[2])
        val forward=mascotNearTarget()
        val target=V9CompanionFollow.target(living.point,viewer,forward,livingObstacles(),V9CompanionFollow.preferredSide(V9CompanionFollow.Side.from(prefs.mascotFollowSidePreference),mascotFollowSide),V9CompanionFollow.Distance.from(prefs.mascotFollowDistance))
        if(target!=null)mascotFollowSide=V9CompanionFollow.side(viewer,forward,target)
        return target
    }
    private fun summonMascot(follow:Boolean){
        dismissOptions();prefs.mascotVisible=true;ensureLivingAnchor()
        mascotArrival.summon()
        mascotFollowRetry.reset()
        mascotFollowSide=0
        livingWelcomed=true
        mascotFollow=follow;mascotStay=!follow;mascotFollowEye=livingWorld.local(eye[0],eye[2])
        mascotRestOnArrival=false;mascotSummon=if(follow)mascotFollowTarget() else mascotNearTarget();mascotFollowAt=0L;mascotSummonFailures=0
        living.resumeRoutine(livingObstacles())
    }
    private fun moveMascotAside(){
        ensureLivingAnchor()
        val obstacles=livingObstacles()
        val viewer=livingWorld.local(eye[0],eye[2])
        val target=V9SpatialAwareness.sideSpot(living.point,viewer,obstacles,obstacles)
        if(target==null){toast("Nenhuma posição lateral livre");return}
        mascotArrival.cancel()
        mascotFollow=false;mascotStay=true;mascotRestOnArrival=false;mascotSummon=target;mascotSummonFailures=0
        living.resumeRoutine(obstacles);dismissOptions()
    }
    private fun buildMascotPosition(){
        optionRows("MINERVA · Posição e distância",listOf(
            "Venha até mim" to {summonMascot(false)},
            (if(mascotFollow)"Me acompanhar · ON" else "Me acompanhar") to {summonMascot(true)},
            ("Distância · "+V9CompanionFollow.Distance.from(prefs.mascotFollowDistance).title) to {buildMascotFollowDistance()},
            ("Lado · "+V9CompanionFollow.Side.from(prefs.mascotFollowSidePreference).title) to {buildMascotFollowSide()},
            "Liberar visão dos monitores" to {moveMascotAside()},
            "Destinos no ambiente" to {buildMascotWaypoints()},
            "Posições favoritas" to {buildMascotSavedPositions()},
            "Fique aqui" to {mascotFollow=false;mascotStay=true;mascotRestOnArrival=false;mascotSummon=null;mascotArrival.cancel();living.resumeRoutine(livingObstacles());dismissOptions()},
            "Posicionar com mouse" to {mascotFollow=false;mascotStay=true;mascotRestOnArrival=false;mascotSummon=null;mascotArrival.cancel();living.resumeRoutine(livingObstacles());dismissOptions();toast("Segure Minerva e use a roda do mouse")},
            "Explorar livremente" to {mascotFollow=false;mascotStay=false;mascotRestOnArrival=false;mascotSummon=null;mascotArrival.cancel();living.resumeRoutine(livingObstacles());buildLivingMovement()}
        ),::buildLivingOptions)
    }
    private fun buildMascotFollowSide(){
        optionRows("MINERVA · Lado de acompanhamento",V9CompanionFollow.Side.values().map{side->
            (side.title+if(prefs.mascotFollowSidePreference==side.ordinal)" · ATIVO" else "") to {
                prefs.mascotFollowSidePreference=side.ordinal
                mascotFollowSide=0
                if(mascotFollow){mascotFollowEye=null;mascotFollowRetry.reset();mascotSummon=null;mascotArrival.cancel();living.resumeRoutine(livingObstacles())}
                dismissOptions()
            }
        },::buildMascotPosition)
    }
    private fun buildMascotFollowDistance(){
        optionRows("MINERVA · Distância de acompanhamento",V9CompanionFollow.Distance.values().map{spacing->
            (spacing.title+if(prefs.mascotFollowDistance==spacing.ordinal)" · ATIVA" else "") to {
                prefs.mascotFollowDistance=spacing.ordinal
                if(mascotFollow){mascotFollowEye=null;mascotFollowRetry.reset();mascotSummon=null;mascotArrival.cancel();living.resumeRoutine(livingObstacles())}
                dismissOptions()
            }
        },::buildMascotPosition)
    }
    private fun goToMascotDestination(destination:V9Waypoints.Destination){
        ensureLivingAnchor()
        val obstacles=livingObstacles()
        val viewer=livingWorld.local(eye[0],eye[2])
        val target=V9Waypoints.resolve(living.point,viewer,destination,obstacles)
        if(target==null){toast("Destino sem caminho livre");return}
        mascotArrival.cancel()
        mascotFollow=false;mascotStay=true;mascotSummon=target
        mascotRestOnArrival=destination.rest;mascotSummonFailures=0;mascotFollowAt=0L
        prefs.mascotVisible=true;livingWelcomed=true
        living.resumeRoutine(obstacles);dismissOptions()
    }
    private fun buildMascotWaypoints(){
        val destinations=if(prefs.environment==WorldCatalog.LOFT)V9LoftFurniture.destinations+V9Waypoints.destinations else V9Waypoints.destinations
        optionRows("MINERVA · Destinos",destinations.map{destination->
            destination.title to {goToMascotDestination(destination)}
        },::buildMascotPosition)
    }
    private fun buildMascotSavedPositions(){
        optionRows("MINERVA · Posições favoritas",(0 until V9SpatialMemory.SLOTS).map{slot->
            val saved=prefs.mascotPosition(slot)
            ("Posição ${slot+1} · "+if(saved==null)"Vazia" else if(saved.rest)"Descanso" else "Salva") to {buildMascotSavedSlot(slot)}
        },::buildMascotPosition)
    }
    private fun buildMascotSavedSlot(slot:Int){
        val saved=prefs.mascotPosition(slot)
        val rows=mutableListOf<Pair<String,()->Unit>>()
        if(saved!=null)rows.add("Ir para posição salva" to {
            goToMascotDestination(V9Waypoints.Destination("Posição ${slot+1}",saved.point,saved.rest))
        })
        rows.add((if(saved==null)"Salvar posição atual" else "Substituir pela posição atual") to {
            ensureLivingAnchor()
            if(prefs.saveMascotPosition(slot,V9SpatialMemory.Saved(living.point,living.seated)))toast("Posição ${slot+1} salva")
            else toast("Posição inválida")
            buildMascotSavedSlot(slot)
        })
        if(saved!=null)rows.add("Excluir posição salva" to {
            optionRows("MINERVA · Excluir posição?",listOf(
                "Confirmar exclusão" to {prefs.clearMascotPosition(slot);buildMascotSavedPositions()},
                "Cancelar" to {buildMascotSavedSlot(slot)}
            ),{buildMascotSavedSlot(slot)})
        })
        optionRows("MINERVA · Posição ${slot+1}",rows,::buildMascotSavedPositions)
    }
    private fun buildCommandHistory(){
        val items=commandHistory.snapshot()
        val rows=mutableListOf<Pair<String,()->Unit>>()
        rows.add("Limpar histórico da sessão" to {commandHistory.clear();buildCommandHistory()})
        if(items.isEmpty())rows.add("Nenhum comando registrado" to {})
        items.forEach{entry->rows.add(entry.title to {})}
        optionRows("MINERVA · Histórico de solicitações",rows,::buildMascotVoiceHelp)
    }
    private fun buildMascotVoiceHelp(){
        optionRows("MINERVA · Comandos de voz",listOf(
            "Prepare meu trabalho / minha produção" to {dismissOptions();host.requestVoice()},
            "Prepare meu momento pessoal" to {dismissOptions();host.requestVoice()},
            "Ajuda com este aplicativo" to {dismissOptions();host.requestVoice()},
            "Sugira um layout / layout inteligente" to {dismissOptions();host.requestVoice()},
            "Salve minha sessão / continue de onde paramos" to {dismissOptions();host.requestVoice()},
            "Modo leitura / modo programação" to {dismissOptions();host.requestVoice()},
            "Modo entretenimento / desfaça o layout" to {dismissOptions();host.requestVoice()},
            "Vamos trabalhar / vamos produzir" to {dismissOptions();host.requestVoice()},
            "Salve a rotina trabalho / pessoal" to {dismissOptions();host.requestVoice()},
            "Modo discreto / natural / animado" to {dismissOptions();host.requestVoice()},
            "Como você está?" to {dismissOptions();host.requestVoice()},
            "Histórico de comandos" to {buildCommandHistory()},
            "Pause a música / próxima música" to {dismissOptions();host.requestVoice()},
            "Retome a música / música anterior" to {dismissOptions();host.requestVoice()},
            "Temperatura / bateria / estado do celular" to {dismissOptions();host.requestVoice()},
            (if(prefs.mascotExtendedWake)"Escuta consecutiva · ON" else "Escuta consecutiva · OFF") to {prefs.mascotExtendedWake=!prefs.mascotExtendedWake;buildMascotVoiceHelp()},
            "Ativar escuta · Ei, Minerva" to {dismissOptions();host.toggleWake()},
            "Abrir Spotify / YouTube / Chrome" to {dismissOptions();host.requestVoice()},
            "Abrir ChatGPT / Netflix / WhatsApp" to {dismissOptions();host.requestVoice()},
            "Modo foco / agrupar monitores" to {dismissOptions();host.requestVoice()},
            "Traga o dock / recupere janela atual" to {dismissOptions();host.requestVoice()},
            "Mostre monitor dois / minimize tela três" to {dismissOptions();host.requestVoice()},
            "Minimize Spotify / restaure Chrome" to {dismissOptions();host.requestVoice()},
            "Organizar janelas / aumentar volume" to {dismissOptions();host.requestVoice()},
            "Me acompanhe pela direita / esquerda" to {dismissOptions();host.requestVoice()},
            "Me acompanhe de perto / de longe" to {dismissOptions();host.requestVoice()},
            "Venha aqui / me acompanhe" to {dismissOptions();host.requestVoice()},
            "Dance em loop / dance minhas favoritas" to {dismissOptions();host.requestVoice()},
            "Próxima dança / dance com a música" to {dismissOptions();host.requestVoice()},
            "Dance / sente-se / acene" to {dismissOptions();host.requestVoice()},
            "Me abrace / mande um beijo" to {host.requestVoice()},
            "Pare / fique aqui" to {host.requestVoice()},
            "Vá para posição um, dois ou três" to {host.requestVoice()},
            "Libere os monitores" to {host.requestVoice()}
        ),::buildLivingOptions)
    }
    private fun buildLivingMovement(){
        optionRows("MINERVA · Movimento",listOf(
            "Explorar o espaço" to {livingRequest("walk")},
            "Caminhar de costas" to {livingRequest("walk_back")},
            "Sentar no chão" to {livingRequest("sit_floor")},
            "Parar / repouso" to {livingRequest("idle")}
        ),::buildLivingOptions)
    }
    private fun buildLivingRoutine(){
        optionRows("MINERVA · Comportamento",listOf(
            (if(prefs.mascotRoutine)"Rotina espontânea · ON" else "Rotina espontânea · OFF") to {
                prefs.mascotRoutine=!prefs.mascotRoutine;ensureLivingAnchor();living.resumeRoutine(livingObstacles());buildLivingRoutine()
            },
            "Personalidade · "+V9ActivityProfile.from(prefs.mascotActivityProfile).title to {buildMascotActivityProfile()},
            "Memória comportamental" to {buildMascotBehaviorMemory()},
            (if(prefs.mascotExpressiveVoice)"Ritmo vocal expressivo · ON" else "Ritmo vocal expressivo · OFF") to {prefs.mascotExpressiveVoice=!prefs.mascotExpressiveVoice;buildLivingRoutine()},
            "Retomar rotina / repouso" to {ensureLivingAnchor();living.resumeRoutine(livingObstacles());dismissOptions()},
            (if(prefs.mascotMusic)"Dançar com música · ON" else "Dançar com música · OFF") to {prefs.mascotMusic=!prefs.mascotMusic;buildLivingRoutine()},
            (if(prefs.mascotSocial)"Reagir à presença · ON" else "Reagir à presença · OFF") to {prefs.mascotSocial=!prefs.mascotSocial;buildLivingRoutine()},
            "Diagnóstico da música" to {buildMascotMusicStatus()},
            "Estado e energia virtual" to {buildMascotDisposition()},
            (if(prefs.mascotFeedback)"Indicadores do mouse · ON" else "Indicadores do mouse · OFF") to {prefs.mascotFeedback=!prefs.mascotFeedback;buildLivingRoutine()},
            "Parar animação" to {livingRequest("idle")}
        ),::buildLivingOptions)
    }
    private var mascotPreferencesLoaded=false
    private fun refreshMascotPreferences(){
        living.learnedPreferences=if(prefs.mascotBehaviorMemory&&prefs.mascotBehaviorAdaptation)prefs.mascotBehaviorCounts() else emptyMap()
    }
    private fun buildMascotBehaviorMemory(){
        val counts=prefs.mascotBehaviorCounts()
        val rows=mutableListOf<Pair<String,()->Unit>>()
        rows.add((if(prefs.mascotBehaviorMemory)"Registrar escolhas · ON" else "Registrar escolhas · OFF") to {prefs.mascotBehaviorMemory=!prefs.mascotBehaviorMemory;refreshMascotPreferences();buildMascotBehaviorMemory()})
        if(prefs.mascotBehaviorMemory){
            rows.add((if(prefs.mascotBehaviorAdaptation)"Adaptar rotina · ON" else "Adaptar rotina · OFF") to {prefs.mascotBehaviorAdaptation=!prefs.mascotBehaviorAdaptation;refreshMascotPreferences();buildMascotBehaviorMemory()})
            V9BehaviorMemory.ranked(counts,v9.clips.keys).take(5).forEach{id->rows.add(((v9.clips[id]?.title?:id)+" · "+counts[id]+" escolhas") to {livingRequest(id)})}
        }
        rows.add("Apagar memória de animações" to {prefs.clearMascotBehavior();refreshMascotPreferences();buildMascotBehaviorMemory()})
        optionRows("MINERVA · Memória comportamental",rows,::buildLivingRoutine)
    }
    private fun buildMascotActivityProfile(){
        optionRows("MINERVA · Personalidade",V9ActivityProfile.values().map{profile->
            (profile.title+if(prefs.mascotActivityProfile==profile.ordinal)" · ATIVA" else "") to {
                prefs.mascotActivityProfile=profile.ordinal;dismissOptions();toast("Minerva · "+profile.title)
            }
        },::buildLivingRoutine)
    }
    private fun buildMascotMusicStatus(){
        val budget=V9ThermalPolicy.budget(thermal.level.ordinal,deviceMemory.low)
        val detected=runCatching{mascotAudio?.isMusicActive==true}.getOrDefault(false)
        val reason=when{
            !prefs.mascotMusic->"Dança automática desligada"
            !budget.dance->"Pausada por calor ou RAM"
            !detected->"Sem áudio de mídia detectado"
            living.manual->"Ação manual em andamento"
            else->"Áudio detectado · feche o menu"
        }
        optionRows("MINERVA · Música",listOf(
            (if(detected)"Áudio de mídia · detectado" else "Áudio de mídia · não detectado") to {buildMascotMusicStatus()},
            reason to {buildMascotMusicStatus()},
            "Temperatura · "+thermal.temperatureLabel to {buildMascotMusicStatus()},
            "Sequência de todas as danças" to {buildMascotDanceMenu()},
            "Testar dança manual" to {livingRequest("rc28_pop_groove")},
            "Voltar à dança automática" to {
                prefs.mascotMusic=true;mascotFollow=false;mascotRestOnArrival=false;mascotSummon=null
                ensureLivingAnchor();living.resumeRoutine(livingObstacles());dismissOptions()
            }
        ),::buildLivingRoutine)
    }
    private fun buildMascotDisposition(){
        val state=living.disposition
        val mood=when(state.mood){
            V9Disposition.Mood.PLAYFUL->"Animada"
            V9Disposition.Mood.CALM->"Tranquila"
            V9Disposition.Mood.RESTING->"Descansando"
        }
        val activity=V9PresenceStatus.title(living.phase,living.key,living.manual,living.dancing,mascotFollow,mascotSummon!=null,living.recoveringEnergy)
        val clipTitle=v9.clips[living.key]?.title?:living.key
        optionRows("MINERVA · Estado atual",listOf(
            "Atividade · $activity" to {buildMascotDisposition()},
            "Animação · $clipTitle" to {buildMascotDisposition()},
            (if(living.danceSequencePaused)"Playlist · pausada para conversa" else if(living.danceSequenceActive)"Playlist · ${living.danceSequencePosition}/${living.danceSequenceSize}" else "Playlist · inativa") to {buildMascotDanceMenu()},
            "Disposição · $mood" to {buildMascotDisposition()},
            "Energia virtual · ${state.energy.toInt()}%" to {buildMascotDisposition()},
            "Descansar" to {livingRequest("sit_floor")},
            "Retomar comportamento" to {living.resumeRoutine(livingObstacles());dismissOptions()}
        ),::buildLivingRoutine)
    }
    private fun buildLivingCategories(){
        val categories=v9.clips.values.filter{it.kind!="bust"}.map{it.category}.distinct()
        optionRows("MINERVA · Biblioteca",categories.map{category->category to {buildLivingCategory(category)}},::buildLivingOptions)
    }
    private fun buildLivingCategory(category:String){
        optionRows("MINERVA · "+category,v9.clips.values.filter{it.category==category&&it.kind!="bust"}.map{c->
            c.title to {if(c.mode=="poses")buildLivingPoses(c) else livingRequest(c.id)}
        },::buildLivingCategories)
    }
    private fun buildLivingPoses(c:V9Clip){
        optionRows(c.title,(0..7).map{i->("Pose "+(i+1)) to {livingRequest(c.id,i)}},{buildLivingCategory(c.category)})
    }
    private var mascotAvoidAt=0L
    private fun updateLivingV9(dt:Float,now:Long){
        mascot.visible=prefs.mascotVisible&&!scanning&&!focusMode&&!environment.isCamera
        if(mascot.visible){
            ensureLivingAnchor()
            val quiet=!options.visible&&!isDown
            val budget=V9ThermalPolicy.budget(thermal.level.ordinal,deviceMemory.low)
            val profile=V9ActivityProfile.from(prefs.mascotActivityProfile)
            if(now>=mediaPollAt){
                mediaPollAt=now+budget.mediaPollMs
                val active=!prefs.ambientSound&&runCatching{mascotAudio?.isMusicActive==true}.getOrDefault(false)
                mediaActive=mediaPresence.sample(now,active,conversationListening||conversationThinking||conversationSpeaking)
            }
            if(conversationListening||conversationThinking||conversationSpeaking)mediaActive=mediaPresence.sample(now,false,true)
            val obstacles=livingObstacles()
            if(!livingWelcomed&&mascotSummon==null&&!homeVisible&&!options.visible&&!isDown){livingWelcomed=true;living.play("wave",true,obstacles)}
            if(quiet&&pressed?.panel!==mascot&&now>=mascotFollowAt){
                mascotFollowAt=now+650L
                val viewer=livingWorld.local(eye[0],eye[2])
                val previous=mascotFollowEye
                if(mascotFollow&&mascotSummon==null&&budget.routine&&!living.manual&&!living.danceSequenceActive&&!conversationListening&&!conversationThinking&&!conversationSpeaking&&mascotFollowRetry.ready(now)&&V9CompanionFollow.needsMove(living.point,viewer,previous,V9CompanionFollow.Distance.from(prefs.mascotFollowDistance))){
                    mascotArrival.cancel();mascotFollowEye=viewer;mascotSummon=mascotFollowTarget();mascotSummonFailures=0
                    mascotFollowRetry.result(now,mascotSummon!=null)
                }
                mascotSummon?.let{destination->
                    if(V9Navigation.distance(living.point,destination)<.15f){
                        val rest=mascotRestOnArrival
                        mascotRestOnArrival=false;mascotSummon=null
                        val greet=mascotArrival.arrived(rest,budget.routine&&!conversationListening&&!conversationThinking&&!conversationSpeaking)
                        if(rest)living.play("sit_floor",false,obstacles)
                        else if(greet){living.finishApproach();living.acknowledgeArrival(obstacles)}
                    }
                    else if((!living.manual||living.phase==V9Behavior.Phase.IDLE)&&!living.approaching(destination)){
                        val reachable=V9Navigation.near(living.point,destination,viewer,obstacles)
                        if(reachable!=null){
                            mascotSummon=reachable;mascotSummonFailures=0
                            living.approach(reachable,obstacles)
                        }else if(++mascotSummonFailures>=3){
                            mascotRestOnArrival=false;mascotSummon=null;mascotSummonFailures=0
                            mascotArrival.cancel();if(mascotFollow)mascotFollowRetry.result(now,false) else toast("Sem caminho livre até você")
                        }
                    }
                }
            }
            if(now>=mascotAvoidAt){
                mascotAvoidAt=now+2500L
                if(budget.routine&&prefs.mascotRoutine&&quiet&&!homeVisible&&cinema==null&&!mediaActive&&
                    !mascotStay&&!mascotFollow&&mascotSummon==null&&living.socialReady()){
                    val viewer=livingWorld.local(eye[0],eye[2])
                    if(obstacles.any{V9SpatialAwareness.occludes(living.point,viewer,it)}){
                        V9SpatialAwareness.sideSpot(living.point,viewer,obstacles,obstacles)?.let{living.approach(it,obstacles)}
                    }
                }
            }
            livingWorld.position(living.point,mascotSocialPos)
            val sx=mascotSocialPos[0]-eye[0];val sy=mascotSocialPos[1]+.35f-eye[1];val sz=mascotSocialPos[2]-eye[2]
            val socialDistance=hypot(hypot(sx,sy),sz)
            val alignment=-(sx*headNow[8]+sy*headNow[9]+sz*headNow[10])/socialDistance.coerceAtLeast(.01f)
            val socialEvent=mascotSocial.tick(dt*1000f,socialDistance,alignment,
                profile.social&&prefs.mascotSocial&&prefs.mascotRoutine&&budget.routine&&quiet&&!homeVisible&&cinema==null&&!mediaActive&&
                mascotSummon==null&&living.socialReady()&&hit?.element?.window==null)
            if(socialEvent!=null&&!conversationListening&&!conversationThinking&&!conversationSpeaking&&!living.danceLoop)living.reactSocial(socialEvent,obstacles)
            val conversation=when{
                !budget.routine||cinema!=null||mascotSummon!=null||!quiet->V9Conversation.State.IDLE
                conversationListening->V9Conversation.State.LISTENING
                conversationSpeaking->V9Conversation.State.SPEAKING
                conversationThinking->V9Conversation.State.THINKING
                else->V9Conversation.State.IDLE
            }
            living.conversation(conversation,obstacles,if(conversationSpeaking)pendingExpression else null)
            // Keep automatic locomotion/routines from starting while interacting with the companion.
            val dialogueActive=conversation!=V9Conversation.State.IDLE
            val initiativeEligible=quiet&&budget.routine&&!homeVisible&&cinema==null&&mascotSummon==null&&!living.manual&&!living.danceSequenceActive&&!wakeArmed&&!conversationListening&&!conversationThinking&&!conversationSpeaking&&hit?.element?.window==null
            val initiativeEvent=initiative.tick(now,profile.spontaneousVoice&&prefs.mascotInitiative&&prefs.mascotRoutine,initiativeEligible,mediaActive,now-mascotLastInput>12000L,workspace=windows.any{!it.closed&&!it.minimized})
            if(initiativeEvent!=null)host.companionComment(V9Initiative.text(initiativeEvent))
            if(now>expressionUntil)pendingExpression=null
            if(conversation==V9Conversation.State.IDLE&&!conversationThinking&&!conversationListening&&!conversationSpeaking&&(!expressionAwaitingSpeech||now>=expressionReadyAt)&&now>=expressionReadyAt&&quiet&&budget.routine&&cinema==null&&!mediaActive&&mascotSummon==null&&!living.danceLoop){
                pendingExpression?.let{expression->if(living.socialReady()){pendingExpression=null;expressionAwaitingSpeech=false;living.express(expression,obstacles)}}
            }
            living.tick(dt*1000f,pressed?.panel!==mascot,quiet&&mascotSummon==null,prefs.mascotRoutine&&budget.routine&&!dialogueActive,obstacles,prefs.mascotMusic&&mediaActive&&budget.dance&&conversation==V9Conversation.State.IDLE,cinema=cinema!=null,stay=mascotStay||mascotFollow,busy=now-mascotLastInput<12000L,allowAutoDance=budget.dance,routineScale=profile.routineScale)
            if(!budget.dissolve)mascotTransition.clear()
            mascotTransition.tick(dt*1000f)
            if(!mascotTransition.active)v9.clearRetainedSprite()
            val old=mascot.elements.firstOrNull()?.tex?:0
            if(mascotVisualKey!=living.key){
                // No dissolves on a seated transition or direct mouse placement.
                val smooth=budget.dissolve&&pressed?.panel!==mascot&&living.phase!=V9Behavior.Phase.SIT_DOWN&&living.phase!=V9Behavior.Phase.STAND&&
                    mascotVisualKey!="sit_floor"&&living.key!="sit_floor"
                mascotTransition.clear();v9.clearRetainedSprite()
                if(smooth&&mascotVisualKey.isNotEmpty()&&old!=0){
                    v9.retainSprite(old)
                    mascotTransition.start(old,mascotVisualMirror,mascotVisualKey,living.key)
                }
                mascotVisualKey=living.key
            }
            v9.constrain(thermal.level.ordinal,deviceMemory.low)
            val tex=v9.texture(living.key,living.frame)
            mascotVisualMirror=living.mirrored
            if(tex==0){mascot.visible=false;mascot.elements.clear()}
            else{
                val e=mascot.elements.firstOrNull()
                if(e==null)mascot.add(Element(0f,0f,V9LibraryGeometry.WIDTH,V9LibraryGeometry.HEIGHT,Shaders.IMAGE).apply{this.tex=tex;blocks=false;onClick={openMascotWheel()}})
                else{e.tex=tex;e.w=V9LibraryGeometry.WIDTH;e.h=V9LibraryGeometry.HEIGHT;e.onClick={openMascotWheel()}}
            }
        }
        if(!mascot.visible){mascotTransition.clear();v9.clearRetainedSprite();mascotVisualKey=""}
        if(mascotIdleBudget.tick(now,mascot.visible,deviceMemory.low))v9.trimWorldSprites()
        if(livingWorld.initialized){
            livingWorld.position(living.point,mascot.targetPos)
            mascot.targetYaw=deg(atan2(eye[0]-mascot.targetPos[0],eye[2]-mascot.targetPos[2]))
            mascot.targetPitch=0f;mascot.settle()
            mascotShadow.targetPos[0]=mascot.pos[0];mascotShadow.targetPos[1]=livingWorld.floor+.012f;mascotShadow.targetPos[2]=mascot.pos[2]
            mascotShadow.settle()
        }
        mascot.update(1f,eye,MotionPolicy.windowEase(dt,mascot.visible))
        mascotShadow.visible=mascot.visible&&mascot.elements.isNotEmpty()
        mascotShadow.update(1f,eye,MotionPolicy.windowEase(dt,mascotShadow.visible))
    }

    private fun recallDock() {
        if(scanning) return
        cancelPress(); dismissOptions()
        dockCustomized=true
        dock.targetYaw=headYawNow(); dock.targetPitch=DragPlacement.DOCK_DEFAULT_PITCH
        toast("Barra de apps recuperada")
    }

    private fun recallFocused() {
        val w=focused?.takeIf { !it.closed }
            ?:windows.firstOrNull { !it.closed && !it.minimized }
        if(w==null) { toast("Nenhum monitor para trazer"); return }
        recallMonitor(w)
    }

    private fun recallMonitor(w:AppWindow) {
        if(scanning || w.closed || w !in windows) return
        cancelPress(); dismissOptions(); exitCinema(true)
        // Restore before computing poses; an explicitly minimized member may cause the usual arc layout.
        restoreWindow(w)
        val yaw=headYawNow(); val pitch=headPitchNow().coerceIn(-30f,30f)
        if(arcMode && !room.active) {
            val members=windows.filter { !it.closed && !it.minimized }
            val selected=poseOf(w)
            val pivot=viewer()
            val before=SpatialNavigation.bearing(selected.pos,pivot)
            val result=SpatialNavigation.recall(selected,members.map { poseOf(it) },pivot,yaw,pitch)
            members.zip(result).forEach { (member,pose) -> applyGroupPose(member,pose,settle=false); member.movedByUser=true }
            arcYaw+=SpatialGesture.angle(yaw-before.yaw)
            arcPitch=(arcPitch+pitch-before.pitch).coerceIn(-30f,30f)
        } else if(room.active) {
            if(arcMode) { toast("Desagrupe para trazer na sala mapeada"); return }
            place(w,yaw,pitch,w.distance)
            w.movedByUser=true
        } else {
            val original=poseOf(w)
            val result=SpatialNavigation.recall(original,listOf(original),viewer(),yaw,pitch).single()
            applyGroupPose(w,result,settle=false)
            w.movedByUser=true
        }
        dockDirty=true
        toast(if(arcMode) "Grupo trazido à visão" else "Monitor "+w.monitorSlot+" recuperado")
    }

    private fun buildNavigationOptions() {
        val rows=windows.filterNot { it.closed }.sortedBy { it.monitorSlot }.map { w ->
            val direction=if(w.minimized) "Min." else directionOf(w).label.ifEmpty { "À frente" }
            ("Trazer "+w.monitorSlot+" · "+direction) to { recallMonitor(w) }
        }
        optionRows("LOCALIZAR · Ctrl+Alt+L",rows,::buildOrganizeOptions)
    }

    private fun updateNavigationHud(now:Long,ease:Float) {
        val w=focused?.takeIf { !it.closed && !it.minimized }
        val allowed=w!=null && !homeVisible && !scanning && cinema==null && !options.visible
        val direction=if(allowed && w!=null) directionOf(w) else SpatialNavigation.Direction.CENTER
        // Freeze the actionable target while a gesture is held.
        if(!isDown && (navigationReadAt<0 || now-navigationReadAt>=250L)) {
            navigationReadAt=now
            navigationHud.visible=allowed && direction!=SpatialNavigation.Direction.CENTER
            if(navigationHud.visible && w!=null) {
                val signature=w.monitorSlot.toString()+direction.name
                if(signature!=navigationSignature) {
                    navigationSignature=signature
                    navigationHud.rebuild {
                        navigationHud.add(Element(0f,0f,.66f,.15f,Shaders.SOLID).apply {
                            radius=.038f; color=SpatialStyle.surface(); onClick={ recallFocused() }
                        })
                        label(navigationHud,"Monitor "+w.monitorSlot+" · "+direction.label,0f,.029f,.031f,650,20f).z=.008f
                        label(navigationHud,"Trazer · Ctrl+Alt+L",0f,-.035f,.025f,500,22f,alpha=.8f).z=.008f
                    }
                }
                navigationHud.targetYaw=headYawNow()
                navigationHud.targetPitch=(headPitchNow()+12f).coerceIn(-65f,65f)
                if(navigationHud.alpha<.05f) { navigationHud.yaw=navigationHud.targetYaw; navigationHud.pitch=navigationHud.targetPitch }
            }
        }
        if(!allowed) navigationHud.visible=false
        navigationHud.update(if(isDown) 0f else ease,eye)
    }

    private fun activateRecent(w:AppWindow) {
        if(scanning || w.closed || w !in windows) { dismissOptions(); toast("Janela não está mais aberta"); return }
        cancelPress()
        dismissOptions()
        restoreWindow(w)
    }

    private fun switchPrevious() {
        if(scanning) return
        val previous=recentMonitors.previous(focused,windows) { !it.closed && !it.minimized }
        if(previous==null) { toast("Nenhuma outra tela aberta"); return }
        activateRecent(previous)
    }

    private fun showRecentOptions() {
        if(scanning) return
        cancelPress()
        openOptions()
        buildRecentOptions()
    }

    private fun buildRecentOptions() {
        val rows=recentMonitors.ordered(windows.filterNot { it.closed }).map { w ->
            val state=when { w.minimized -> "min."; w===focused -> "ativo"; else -> "aberto" }
            ("${w.monitorSlot} · ${w.app.label.take(15)} · "+state) to { activateRecent(w) }
        }.toMutableList()
        if(rows.isEmpty()) rows.add("Nenhuma tarefa aberta" to { dismissOptions(); setHome(true) })
        rows.add("Alternar anterior" to { switchPrevious() })
        optionRows("RECENTES · Ctrl+Alt+T",rows,::buildMonitorManager)
    }

    private fun showMonitorManager() {
        if(scanning) return
        openOptions()
        buildMonitorManager()
    }

    private fun buildMonitorManager() {
        val rows=mutableListOf<Pair<String,()->Unit>>()
        for(slot in 1..MAX_WINDOWS) {
            val w=windows.firstOrNull { it.monitorSlot==slot && !it.closed }
            if(w!=null) {
                val state=if(w.minimized) " · min." else if(w===focused) " · ativo" else ""
                rows.add(("$slot  "+w.app.label.take(17)+state) to { selectMonitor(slot) })
            } else rows.add(("$slot  · livre") to { dismissOptions(); setHome(true) })
        }
        rows.addAll(DesktopMenu.windowTail.map(::desktopRow))
        optionRows("JANELAS · Ctrl+Alt+1–3",rows,::buildOptions)
    }

    private fun buildPerformanceOptions() {
        val rows=mutableListOf<Pair<String,()->Unit>>()
        val mem=if(deviceMemory.known) String.format(Locale.US,"RAM livre %.1f / %.1f GiB",
            deviceMemory.available/1073741824.0,deviceMemory.total/1073741824.0) else "RAM · aguardando leitura"
        rows.add((mem+if(deviceMemory.low) " !" else "") to { buildPerformanceOptions() })
        windows.sortedBy { it.monitorSlot }.forEach { w ->
            val mb=MonitorBudget.rgbaTripleBytes(w.pixelW,w.pixelH)/1048576L
            rows.add(("${w.monitorSlot} · ${w.sampledUpdates} q/s · ~${mb} MiB*") to { buildPerformanceOptions() })
        }
        rows.add((if(prefs.adaptiveMonitors) "Economia por monitor: SIM" else "Economia por monitor: NÃO") to {
            prefs.adaptiveMonitors=!prefs.adaptiveMonitors; buildPerformanceOptions()
        })
        rows.add("Diagnóstico de sessão" to { buildSessionDiagnostics() })
        rows.add("Atualizar leituras" to { buildPerformanceOptions() })
        rows.add("Voltar" to { buildSystemOptions() })
        optionRows("RAM · *3 buffers RGBA estimados",rows)
    }

    private fun buildSessionDiagnostics() {
        val connected=if(shell.service!=null) "Conectado" else "Desconectado"
        val ready=windows.count { it.acceptsInput }
        optionRows("DIAGNÓSTICO · Sessão",listOf(
            performanceText to { buildSessionDiagnostics() },
            ("Fila · "+inputResets+" cancelamentos") to { buildSessionDiagnostics() },
            ("Telas prontas · "+ready+"/"+windows.size) to { buildSessionDiagnostics() },
            ("Shizuku · "+connected) to { buildSessionDiagnostics() },
            "Atualizar leituras" to { buildSessionDiagnostics() }
        ),::buildPerformanceOptions)
    }

    fun onScroll(h: Float, v: Float) {
        val target = hit ?: return
        val win = target.element?.window
        if(options.visible) {
            if(paletteOpen) { if(target.panel===options && v!=0f) shiftPalette(if(v<0) 1 else -1); return }
            if(centerOpen) return
            if(target.panel===options && v!=0f) {
                val next=(optionsPage+if(v<0) 1 else -1).coerceIn(0,SpatialStyle.pages(optionsRows.size)-1)
                if(next!=optionsPage) { optionsPage=next; optionsSelected=-1; renderOptions() }
            }
            return
        }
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
        val clock = SystemClock.uptimeMillis()
        if (handSeen && clock - lastHandAt > 700L) handGone()
        val wasRecovery = recovery.active
        recovery.tick(clock, stereo, mouse.active || mousePresent, prefs.hands, handSeen && clock - lastHandAt <= 700L, closeness < 0.35f)
        if (!wasRecovery && recovery.active) {
            cancelPress(); wrist.visible = false; dwell = 0f; dwellElement = null; dwellSpent = false
            // The emergency control is available without interrupting the workspace.
        } else if (wasRecovery && !recovery.active) {
            cancelPress(); handNeedsOpen = false; dwell = 0f; dwellElement = null; dwellSpent = false
            toast("Controle pelas mãos restaurado")
        }
        if (!stereo&&touching) return
        if (mouse.active) { aimMouse(); return }
        if (mousePresent) return // a connected mouse owns input even before the first movement
        if (recovery.active) { pointerActive = true; return }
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
        if (recovery.simulated(SystemClock.uptimeMillis())) return
        points.copyInto(tipTarget)
        closeness = close
        // If an open palm faces the user for a moment, the wrist menu opens.
        val now = SystemClock.uptimeMillis()
        lastHandAt = now
        if (close < 0.35f) handNeedsOpen = false
        if (!mousePresent && !recovery.active && !mouse.active && prefs.wristMenu && !scanning && !isDown && palm > 0.5f && close < 0.35f) {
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
        if (handPressed) cancelPress()
        handSeen = false
        handNeedsOpen = true
        palmSince = 0L
        closeness = 0f
    }

    fun handCancel() { if (handPressed) cancelPress(); handNeedsOpen = true }

    private fun aimMouse() {
        pointerActive = true
        if (mouseClickHeld && !mouseDragOccurred) {
            val dx=mouseAnchor[0]-eye[0]; val dy=mouseAnchor[1]-eye[1]; val dz=mouseAnchor[2]-eye[2]
            val n=hypot(hypot(dx,dy),dz)
            if(n>.001f) { ray[0]=dx/n; ray[1]=dy/n; ray[2]=dz/n; return }
        }
        toWorld(mouse.x,mouse.y,ray)
    }

    /** Keep the click point on its original world target despite head movement. */
    private fun lockMousePoint(target:Hit?) {
        val depth=target?.t ?: 2f
        for(i in 0..2) mouseAnchor[i]=eye[i]+ray[i]*depth
    }

    /** Resume head-relative movement from the locked point, without a release jump. */
    private fun resumeMousePoint(dx:Float=0f,dy:Float=0f) {
        val forward=-(ray[0]*headNow[8]+ray[1]*headNow[9]+ray[2]*headNow[10])
        if(forward>.08f) {
            val x=(ray[0]*headNow[0]+ray[1]*headNow[1]+ray[2]*headNow[2])/forward
            val y=(ray[0]*headNow[4]+ray[1]*headNow[5]+ray[2]*headNow[6])/forward
            mouse.rebase(x+dx,y+dy)
        }
    }

    fun mousePresence(connected: Boolean) {
        if (mousePresent == connected) return
        mousePresent = connected
        if (connected) {
            if (handPressed) cancelPress()
            wrist.visible = false; wrist.alpha = 0f
            recoveryPanel.visible = false; recoveryPanel.alpha = 0f
            dwell = 0f; dwellElement = null
        } else mouseOff()
    }

    fun cancelMouseButtons() {
        if (mouse.active) cancelPress()
        contextWindow?.touchCancel(); contextWindow = null
        mouse.releaseButtons()
    }

    fun cancelQueuedMouse() {
        inputResets++
        cancelPress()
        cancelMouseButtons()
        hoverWindow?.mouseHoverExit(); hoverWindow=null
        mouse.resetMotionOrigin()
    }

    private fun updateMouseHover() {
        if (!mouse.active || isDown || contextWindow != null) return
        val target = hit
        val win = if(options.visible) null else target?.element?.window
        val next = win?.takeIf { it.desktop && it.acceptsInput }
        if (hoverWindow !== next) {
            hoverWindow?.mouseHoverExit()
            hoverWindow = next
        }
        if (next != null && target != null)
            next.mouseHover(target.x / next.width + .5f, .5f - target.y / next.height)
    }

    /** Middle button is always the Minerva menu. Right click in DeX is native context click. */
    fun mouseInput(x: Float, y: Float, relative: Boolean, move: Boolean, buttons: Int,
                   width: Int, height: Int, stereo: Boolean, scrollH: Float, scrollV: Float): Boolean {
        mousePresence(true)
        val wasActive = mouse.active
        val wasSecondary = mouse.secondaryDown
        val edges = mouse.update(x,y,relative,move,buttons,width,height,stereo,scrollH != 0f || scrollV != 0f)
        if (!mouse.active) return false
        if (!wasActive) { cancelPress(); wrist.visible = false; wrist.alpha = 0f; dwell = 0f }
        aimMouse()
        if (mouseClickHeld && !mouseDragOccurred && mouse.dragging && edges.moved) {
            resumeMousePoint(edges.dx,edges.dy)
            mouseDragOccurred=true
            aimMouse()
        }
        hit = pick()
        if (edges.hands) {
            cancelMouseButtons()
            if (scanning) finishScan("Mapeamento ignorado") else if (options.visible) dismissOptions() else openOptions()
            return false
        }
        val target = hit
        val desktop = target?.element?.window?.takeIf { !options.visible && it.desktop && it.acceptsInput }
        if (edges.home) {
            cancelPress()
            contextWindow?.touchCancel(); contextWindow=null
            if(target?.panel===mascot&&v9.available){openMascotWheel()}
            else if (desktop != null && target != null) {
                contextWindow = desktop
                desktop.beginContextMouse(target.x / desktop.width + .5f, .5f - target.y / desktop.height)
            } else if (scanning) finishScan("Mapeamento ignorado") else if (options.visible) dismissOptions() else openOptions()
        }
        if (wasSecondary && !mouse.secondaryDown) {
            contextWindow?.endContextMouse(); contextWindow = null
        }
        if (contextWindow == null) {
            if (edges.press && !edges.home) {
                lockMousePoint(hit)
                press()
                mouseClickHeld=isDown
                mouseDragOccurred=false
            }
            if(isDown&&mouseClickHeld&&pressed?.panel===mascot&&scrollV!=0f){
                if(!mouseDragOccurred)resumeMousePoint()
                mascotScrollDepth=(mascotScrollDepth+scrollV*.28f).coerceIn(-10f,10f)
                mouseDragOccurred=true;gestureMoved=true;aimMouse();drag()
            }
            if (isDown && mouseClickHeld && mouseDragOccurred && edges.moved) drag()
            if (edges.release) {
                if(mouseClickHeld && !mouseDragOccurred) resumeMousePoint()
                release()
                aimMouse()
                hit=pick()
            }
            if (!mouse.primaryDown && (scrollH != 0f || scrollV != 0f)) onScroll(scrollH, scrollV)
            updateMouseHover()
        }
        return false
    }

    fun mouseOff() {
        cancelMouseButtons()
        dismissOptions()
        hoverWindow?.mouseHoverExit(); hoverWindow = null
        mouse.clear(); handGone()
    }

    fun handPress() {
        if (isDown || mousePresent || recovery.active || mouse.active || handNeedsOpen || !handSeen) return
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

    /** Tracking loss / Android cancellation is not a click or a resize commit. */
    fun cancelPress() {
        pinchOrigin=null
        mascotDirect.cancel()
        finishGroupDrag(restore=true)
        clearSnap()
        val p = pressed
        if(p?.panel===dock && p.element?.grab==true) {
            dockCustomized=dockStartCustom; dock.targetYaw=dockStartYaw; dock.targetPitch=dockStartPitch
        }
        mascotDragOrigin=null
        pressed = null
        isDown = false
        handPressed = false
        gazeStart = null
        gestureMoved = false
        mouseClickHeld=false; mouseDragOccurred=false
        p?.element?.window?.touchCancel()
        if (p?.element?.corner == true) {
            windows.firstOrNull { it.panel === p.panel }?.let { w ->
                if (w.preview != null) {
                    w.preview = null
                    resizeOldTarget.copyInto(w.panel.targetPos)
                    w.panel.targetScale=resizeOldScale
                    w.panel.targetYaw=resizeOldYaw; w.panel.targetPitch=resizeOldPitch
                    w.movedByUser=resizeOldMoved
                    buildWindow(w)
                }
            }
        }
    }

    /** true if the press landed on something. */
    fun press(): Boolean {
        if (isDown) return true
        val h = pick()
        if(h?.panel!==mascot)mascotDirect.cancel()
        if (options.visible && h?.panel !== options) { dismissOptions(); return true }
        hit = h
        pressed = h
        isDown = true
        downAt = SystemClock.uptimeMillis()
        longFired = false
        swiped = false
        gestureMoved = false
        // Pressing outside the wrist menu closes it.
        if (wrist.visible && h?.panel !== wrist) wrist.visible = false
        val e = h?.element
        if (e?.window != null) {
            focus(e.window!!)
            e.window!!.touchDown(h.x / e.w + 0.5f, 0.5f - h.y / e.h, handPressed, mouse.active)
        }
        pressYaw = rayYaw()
        pressPitch = rayPitch()
        grabYaw = rayYaw()
        grabPitch = rayPitch()
        if(h?.panel===mascot&&v9.available&&(mouse.active||directTouch)){
            mascotDragOrigin=living.point
            mascotScrollDepth=0f
            mascotDragDepth=h.t.coerceIn(1.4f,6f)
            mascotDragWorldYaw=rayYaw()
        }
        if (e?.grab == true) {
            clearSnap()
            if(h.panel===dock) {
                dockStartCustom=dockCustomized; dockStartYaw=dock.yaw; dockStartPitch=dock.pitch
                dockCustomized=true; dock.targetYaw=dock.yaw; dock.targetPitch=dock.pitch
            } else {
                beginGroupDrag()
                windows.firstOrNull { it.panel === h.panel }?.let(::focus)
            }
            grabStartScale=h.panel.scale; grabFacingYaw=h.panel.yaw; grabFacingPitch=h.panel.pitch
            // Direction and distance of the window center as seen from the head.
            val to = FloatArray(3) { h.panel.pos[it] - eye[it] }
            grabDistance = hypot(hypot(to[0], to[1]), to[2]).coerceAtLeast(0.3f)
            grabYaw = angle(deg(atan2(-to[0], -to[2])) - grabYaw)
            grabPitch = deg(asin((to[1] / grabDistance).coerceIn(-1f, 1f))) - grabPitch
            grabInitialYaw = rayYaw() + grabYaw
            grabInitialPitch = rayPitch() + grabPitch
            grabStartDistance = grabDistance
        }
        if (e?.corner == true) {
            windows.firstOrNull { it.panel === h.panel }?.let { w ->
                focus(w)
                resizeInitialW = w.width
                resizeInitialH = w.height
                resizeInitialSize = w.size
                resizeStartX = h.x + e.x
                resizeStartY = h.y + e.y
                // Freeze the initial plane to avoid feedback as the corner moves.
                w.panel.matrix.copyInto(resizePlane.matrix)
                resizePlane.scale = w.panel.scale
                w.panel.pos.copyInto(resizeOrigin)
                w.panel.targetPos.copyInto(resizeOldTarget)
                resizeOldScale = w.panel.targetScale
                resizeOldYaw = w.panel.targetYaw
                resizeOldPitch = w.panel.targetPitch
                resizeOldMoved = w.movedByUser
            }
        }
        return e != null
    }

    private fun focus(win: AppWindow?) {
        if (win!=null && (win.closed || win.minimized || win !in windows)) return
        if (focused !== win) { focused?.let { releaseKeyboard(it) }; focused = win; dockDirty = true; if(win!=null && !v9.available && !mascotManual && !animationAvailable) mascotReact(3,1400L) }
        if(win!=null) recentMonitors.touch(win)
    }

    private fun beginGroupDrag() {
        groupStart=emptyList()
        if(!arcMode || cinema!=null || room.active) return
        val members=windows.filter { !it.closed && !it.minimized }
        if(members.size<2) return
        groupPivot=GroupMotion.Vec(eye[0],eye[1],eye[2])
        groupStartYaw=arcYaw; groupStartPitch=arcPitch
        groupStart=members.map { w ->
            val p=w.panel
            GroupStart(w,GroupMotion.Pose(GroupMotion.Vec(p.pos[0],p.pos[1],p.pos[2]),p.yaw,p.pitch,p.scale),
                GroupMotion.Pose(GroupMotion.Vec(p.targetPos[0],p.targetPos[1],p.targetPos[2]),p.targetYaw,p.targetPitch,p.targetScale),
                w.movedByUser,w.distance)
        }
        groupRadius=groupStart.map { hypot(it.pose.pos.x-groupPivot.x,it.pose.pos.z-groupPivot.z) }.average().toFloat()
    }

    private fun applyGroupPose(w:AppWindow,pose:GroupMotion.Pose,settle:Boolean=true) {
        if(w.closed) return
        val p=w.panel
        p.targetPos[0]=pose.pos.x; p.targetPos[1]=pose.pos.y; p.targetPos[2]=pose.pos.z
        p.targetYaw=pose.yaw; p.targetPitch=pose.pitch; p.targetScale=pose.scale
        w.distance=hypot(hypot(p.targetPos[0]-eye[0],p.targetPos[1]-eye[1]),p.targetPos[2]-eye[2])
        if(settle) { p.settle(); p.update(1f,eye,opacityEase=0f) }
    }

    private fun moveGroup(yawDelta:Float,pitchDelta:Float) {
        if(groupStart.isEmpty()) return
        val pitch=(groupStartPitch+pitchDelta).coerceIn(-30f,30f)
        val vertical=GroupMotion.vertical(groupRadius,groupStartPitch,pitch)
        groupStart.forEach { entry ->
            applyGroupPose(entry.window,GroupMotion.rotate(entry.pose,groupPivot,yawDelta,vertical))
            entry.window.movedByUser=true
        }
        arcYaw=groupStartYaw+yawDelta; arcPitch=pitch
    }

    private fun finishGroupDrag(restore:Boolean) {
        if(groupStart.isEmpty()) return
        if(restore && gestureMoved) {
            groupStart.forEach { entry ->
                applyGroupPose(entry.window,entry.pose)
                applyGroupPose(entry.window,entry.target,settle=false)
                entry.window.movedByUser=entry.moved; entry.window.distance=entry.distance
            }
            arcYaw=groupStartYaw; arcPitch=groupStartPitch
        }
        groupStart=emptyList()
        dockDirty=true
    }

    private fun positionResized(w: AppWindow, width:Float, height:Float) {
        val p=w.panel
        val offset=CornerResize.centerOffset(resizeInitialW,resizeInitialH,width,height)
        for (i in 0..2) p.targetPos[i] = resizeOrigin[i] +
            resizePlane.matrix[i]*offset.w + resizePlane.matrix[4+i]*offset.h
        p.targetScale=resizePlane.scale
        // Hold the opposite corner stationary while dragging.
        p.targetYaw=p.yaw; p.targetPitch=p.pitch
        p.targetPos.copyInto(p.pos)
        w.movedByUser=true
    }

    private fun drag() {
        val p = pressed ?: return
        if(p.panel===mascot&&v9.available&&(mouse.active||directTouch)){
            if(pinchOrigin!=null)return
            mascotDirect.cancel()
            val origin=mascotDragOrigin?:return
            val dx=angle(rayYaw()-pressYaw);val dy=rayPitch()-pressPitch
            if(!gestureMoved&&hypot(dx,dy)<.35f)return
            gestureMoved=true
            val a=Math.toRadians((mascotDragWorldYaw-livingWorld.heading).toDouble())
            val lateral=(-Math.toRadians(dx.toDouble())*mascotDragDepth).toFloat()
            val depth=(-Math.toRadians(dy.toDouble())*mascotDragDepth).toFloat()+mascotScrollDepth
            val raw=V9Navigation.Point(origin.x+lateral*kotlin.math.cos(a).toFloat()+depth*kotlin.math.sin(a).toFloat(),origin.z-lateral*kotlin.math.sin(a).toFloat()+depth*kotlin.math.cos(a).toFloat())
            val next=V9Navigation.bounded(raw)
            val viewer=livingWorld.local(eye[0],eye[2])
            if(V9Navigation.distance(next,viewer)>=.9f&&living.relocate(next,livingObstacles())){
                mascotFollow=false;mascotStay=true;mascotRestOnArrival=false;mascotSummon=null;mascotArrival.cancel()
            }
            return
        }
        val e = p.element
        val win = e?.window
        when {
            win != null -> if (p.panel.intersect(eye, ray, tmp)) win.touchMove(tmp[0] / e.w + 0.5f, 0.5f - tmp[1] / e.h)
            e?.corner == true -> {
                val w = windows.firstOrNull { it.panel === p.panel } ?: return
                if (!resizePlane.intersect(eye, ray, tmp)) return
                val dx = tmp[0] - resizeStartX
                val dy = resizeStartY - tmp[1]
                if (!gestureMoved && hypot(dx, dy) < if (mouse.active) 0.004f else 0.022f) return
                gestureMoved = true
                val next = if (w.desktop) CornerResize.proportional(resizeInitialW,resizeInitialH,dx,dy,
                    .5f/resizeInitialSize,2.5f/resizeInitialSize) else CornerResize.free(resizeInitialW,resizeInitialH,dx,dy,handPressed)
                val nw = if (w.desktop) next.w else w.clampMeters(next.w)
                val nh = if (w.desktop) next.h else w.clampMeters(next.h)
                val old = w.preview
                if (old == null || abs(old[0] - nw) > 0.003f || abs(old[1] - nh) > 0.003f) {
                    w.preview = floatArrayOf(nw, nh)
                    positionResized(w,nw,nh)
                    buildWindow(w)
                }
            }
            e?.grab == true -> {
                val reach = if (handPressed && depthAtPress > 0.05f) handDepth / depthAtPress else 1f
                val yawDelta = angle(rayYaw() - pressYaw)
                val pitchDelta = rayPitch() - pressPitch
                if (!gestureMoved && !SpatialGesture.intentionalMove(yawDelta, pitchDelta, reach, handPressed)) return
                gestureMoved = true
                val zone=if(handPressed) 1.5f else .6f
                if(p.panel===dock) {
                    val next=DragPlacement.dock(dockStartYaw,dockStartPitch,SpatialGesture.deadZone(yawDelta,zone),SpatialGesture.deadZone(pitchDelta,zone))
                    dock.targetYaw=next.yaw; dock.targetPitch=next.pitch
                    dock.update(1f,eye,opacityEase=0f)
                    return
                }
                val w=windows.firstOrNull { it.panel===p.panel && !it.closed } ?: return
                if(groupStart.isNotEmpty()) {
                    moveGroup(SpatialGesture.deadZone(yawDelta,zone),SpatialGesture.deadZone(pitchDelta,zone))
                    return
                }
                arcMode = false
                w.movedByUser = true
                val factor = SpatialGesture.reachFactor(reach)
                val yaw=grabInitialYaw+SpatialGesture.deadZone(yawDelta,zone)
                val pitch=(grabInitialPitch+SpatialGesture.deadZone(pitchDelta,zone)).coerceIn(-60f,60f)
                place(w,yaw,pitch,grabStartDistance*factor)
                if(!room.active) {
                    w.panel.targetScale=grabStartScale
                    w.panel.targetYaw=DragPlacement.windowFacing(grabFacingYaw,grabInitialYaw,yaw)
                    w.panel.targetPitch=DragPlacement.windowPitch(grabFacingPitch,grabInitialPitch,pitch)
                    w.panel.settle(); w.panel.update(1f,eye,opacityEase=0f)
                }
                previewSnap(w)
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
        if (e?.onLong != null && !mouseClickHeld && !longFired && !swiped && !handPressed && SystemClock.uptimeMillis() - downAt > 800 && hit?.element === e) {
            longFired = true
            e.onLong?.invoke()
        }
    }

    fun release() {
        val mouseTap=mouseClickHeld && !mouseDragOccurred
        mouseClickHeld=false; mouseDragOccurred=false
        if (!isDown) return
        isDown = false
        val p = pressed
        pressed = null
        mascotDragOrigin=null
        if(p?.panel===mascot&&v9.available){
            if(!gestureMoved&&(mouseTap||directTouch)&&mascot.visible){
                val action=mascotDirect.tap(SystemClock.uptimeMillis(),p.x/V9LibraryGeometry.WIDTH,p.y/V9LibraryGeometry.HEIGHT)
                if(action==V9DirectInteraction.Action.AFFECTION){
                    val zone=if(living.key=="idle")mascotDirect.zone(p.x/V9LibraryGeometry.WIDTH,p.y/V9LibraryGeometry.HEIGHT,living.mirrored) else V9DirectInteraction.Zone.OTHER
                    mascotDirect.reaction(zone,v9.clips.keys)?.let{livingRequest(it)}
                }
            }else mascotDirect.cancel()
            return
        }
        val e = p?.element ?: return
        if (e.window != null) e.window!!.touchUp()
        else if (e.corner) windows.firstOrNull { it.panel === p.panel }?.let { w ->
            w.preview?.let { (pw, ph) ->
                w.preview = null
                w.resizeTo(pw, ph)
                positionResized(w,w.width,w.height)
                w.distance = hypot(hypot(w.panel.targetPos[0]-eye[0],w.panel.targetPos[1]-eye[1]),w.panel.targetPos[2]-eye[2])
            }
            buildWindow(w)
            if (arcMode && cinema == null) layoutArc()
        }
        else if(e.grab && p.panel===dock) {
            if(!gestureMoved) { dockCustomized=dockStartCustom; dock.targetYaw=dockStartYaw; dock.targetPitch=dockStartPitch }
        }
        else if(e.grab && gestureMoved) {
            if(groupStart.isNotEmpty()) finishGroupDrag(restore=false)
            else windows.firstOrNull { it.panel===p.panel }?.let(::commitSnap)
            clearSnap()
        }
        else if (!longFired && !swiped) {
            finishGroupDrag(restore=false)
            clearSnap()
            // Small slips during a hand press must not cancel the click.
            val steady = handPressed && hypot(angle(rayYaw() - pressYaw), rayPitch() - pressPitch) < 2.5f
            val stableMouseTap=mouseTap && p.panel.visible && p.panel.elements.any { it === e }
            if (stableMouseTap || hit?.element === e || (steady && hit?.panel === p.panel && hit?.element == null)) e.onClick?.invoke()
        }
    }

    private fun panels(): List<Panel> = buildList {
        if (options.visible) add(options)
        if (heatHud.alpha > 0.01f) add(heatHud)
        if(navigationHud.alpha>.01f) add(navigationHud)
        if (!mousePresent && !mouse.active && recoveryPanel.alpha > 0.01f) add(recoveryPanel)
        if (wrist.alpha > 0.01f) add(wrist)
        if (toast.alpha > 0.01f) add(toast)
        if (status.alpha > 0.01f) add(status)
        if (tabs.alpha > 0.01f) add(tabs)
        if (dock.alpha > 0.01f) add(dock)
        if (home.alpha > 0.01f) add(home)
        if (scan.alpha > 0.01f) add(scan)
        // Nearer windows cover farther ones.
        val worldPanels=windows.filter { it.panel.alpha>.01f || it.panel.visible }.map { it.panel }.toMutableList()
        if(mascot.alpha>.01f && mascot.elements.isNotEmpty()) worldPanels.add(mascot)
        worldPanels.sortedBy { p -> hypot(hypot(p.pos[0]-eye[0],p.pos[1]-eye[1]),p.pos[2]-eye[2]) }.forEach { add(it) }
    }

    private fun pick(): Hit? {
        if (!pointerActive) return null
        for (panel in if(options.visible) listOf(options) else panels()) {
            if(panel===mascot && (!v9.available||!(mouse.active||directTouch))) continue
            // Visibility may change within the same batch of input events, before the next frame.
            val w=windows.firstOrNull { it.panel===panel }
            if(w!=null && !FocusPolicy.visible(w.minimized,homeVisible,scanning,w.monitorSlot,cinema?.monitorSlot ?: 0,focusMode,focused?.monitorSlot ?: 0)) continue
            if(panel===home && (!homeVisible || scanning)) continue
            if(panel===dock && (homeVisible || scanning || cinema!=null)) continue
            if (!panel.visible || panel.alpha < 0.4f || !panel.intersect(eye, ray, tmp)) continue
            val (x, y, t) = tmp
            var blocked = false
            for (i in panel.elements.indices.reversed()) {
                val e = panel.elements[i]
                if(e.secondaryChrome && w!=null && !SpatialStyle.chromeVisible(w===focused || w===cinema,isDown && pressed?.panel===panel)) continue
                if (e.alpha < 0.4f || !(e.interactive || e.blocks)) continue
                if (abs(x - e.x) <= e.w / 2 + e.hitPad && abs(y - e.y) <= e.h / 2 + e.hitPad) {
                    if(panel===mascot&&!v9.hit(e.tex,(x-e.x)/e.w+.5f,.5f-(y-e.y)/e.h,living.mirrored))continue
                    if (e.interactive) return Hit(panel, e, x - e.x, y - e.y, t)
                    blocked = true
                }
            }
            if (blocked) return Hit(panel, null, x, y, t)
        }
        if(options.visible) return null
        // Allow page swipes from empty space too.
        if (homeVisible && !scanning && home.intersect(eye, ray, tmp) && abs(tmp[0]) < 0.95f && abs(tmp[1]) < 0.75f) return Hit(home, null, tmp[0], tmp[1], tmp[2])
        return null
    }

    private fun simulateHandLoss() {
        if (!prefs.stereo) { toast("Use o modo óculos VR para este teste"); return }
        if (mouse.active || mousePresent) { toast("Desconecte o mouse para simular a recuperação sem mouse"); return }
        cancelPress(); handGone()
        recovery.simulate(SystemClock.uptimeMillis())
        recoverySignature = ""
        recoveryShown = false
        dwell = 0f; dwellElement = null; dwellSpent = false
        toast("Teste: dados da mão ignorados por 15 s")
    }

    private fun updateRecoveryPanel(now: Long, ease: Float) {
        val visible = recovery.active && !mouse.active && !mousePresent && (prefs.hands || recovery.simulated(now) || recovery.fullGaze || recovery.retryPending)
        recoveryPanel.visible = visible
        if (visible) {
            val yaw = deg(atan2(headNow[8], headNow[10]))
            val pitch = deg(asin((-headNow[9]).coerceIn(-1f,1f)))
            if (!recoveryShown || (dwell < 0.05f && !isDown &&
                    (abs(angle(yaw-recoveryPanel.targetYaw)) > 30f || abs(pitch-recoveryAnchorPitch) > 25f))) {
                recoveryAnchorPitch = pitch
                recoveryPanel.targetYaw = yaw
                recoveryPanel.targetPitch = (pitch - 20f).coerceIn(-70f,55f)
                if (!recoveryShown) { recoveryPanel.yaw = yaw; recoveryPanel.pitch = recoveryPanel.targetPitch }
            }
            val signature = "${recovery.simulated(now)}|${recovery.retryPending}|${recovery.fullGaze}"
            if (signature != recoverySignature) {
                recoverySignature = signature
                recoveryPanel.rebuild {
                    recoveryPanel.add(Element(0f, 0f, 1.19f, 0.29f, Shaders.SOLID).apply {
                        radius = 0.055f; color = floatArrayOf(0.06f,0.085f,0.11f,0.96f)
                    })
                    val title = when {
                        recovery.simulated(now) -> "TESTE · mão indisponível"
                        recovery.retryPending -> "Mostre a mão aberta à câmera"
                        recovery.fullGaze -> "OLHAR · controle ativo"
                        else -> "SEM MÃOS · olhe por 1,8 s"
                    }
                    label(recoveryPanel, title, 0f, 0.075f, 0.036f, 650).z = 0.006f
                    fun action(name: String, x: Float, selected: Boolean = false, run: () -> Unit) {
                        recoveryPanel.add(Element(x, -0.055f, 0.26f, 0.10f, Shaders.SOLID).apply {
                            radius = 0.04f; color = if (selected) floatArrayOf(0.18f,0.46f,0.60f,1f) else floatArrayOf(0.18f,0.23f,0.29f,1f)
                            onClick = run
                        })
                        label(recoveryPanel, name, x, -0.055f, 0.033f, 600).z = 0.008f
                    }
                    action("Menu", -0.43f) { if (scanning) finishScan("Mapeamento ignorado"); setHome(true) }
                    action("Olhar", -0.145f, recovery.fullGaze) { recovery.enableGaze(); toast("Olhar seleciona botões e aplicativos") }
                    action("Mãos", 0.145f, recovery.retryPending) {
                        cancelPress(); handGone(); recovery.retry(SystemClock.uptimeMillis())
                        prefs.hands = true
                        host.retryHands()
                    }
                    action("Voltar", 0.43f) {
                        if (scanning) finishScan("Mapeamento ignorado")
                        else if (!homeVisible && focused != null) focused?.let(::back)
                        else if (windows.isNotEmpty()) setHome(false)
                    }
                }
            }
        }
        recoveryShown = visible
        recoveryPanel.update(ease, eye)
    }

    private fun updateDwell(dt: Float) {
        val e = hit?.element
        val emergency = recovery.active && !mouse.active && !mousePresent
        val allowed = if (emergency) hit?.panel === recoveryPanel || recovery.fullGaze else prefs.dwell && !handSeen
        if (mousePresent || mouse.active || !allowed || isDown || e == null || e.grab || e.corner || e.window?.acceptsInput == false) {
            dwell = 0f
            dwellElement = e
            return
        }
        val still = ray[0] * dwellRay[0] + ray[1] * dwellRay[1] + ray[2] * dwellRay[2] > DWELL_COS
        if (e !== dwellElement || ((emergency || e.window != null) && !still)) {
            dwellElement = e
            ray.copyInto(dwellRay)
            dwell = 0f
            dwellSpent = false
        }
        if (dwellSpent) return
        dwell += dt / if (emergency) 1.8f else if (e.window != null) 1.5f else 1.1f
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
        if(!FocusPolicy.keepFocus(focusMode,windows.count { !it.closed && !it.minimized })) leaveFocusMode()
        environment.dim=FocusPolicy.dim(cinema!=null,focusMode,!environment.isCamera,homeVisible,scanning)
        environment.brightness = prefs.ambientLevel / 100f
        environment.atmosphere=V9Atmosphere.from(prefs.beachAtmosphere)
        environment.rain=V9Rain.intensity(prefs.beachRain,thermal.level.ordinal,deviceMemory.low)
        environment.update(dt)
        if (now - lastStatusAt >= 500L) { lastStatusAt = now; refreshStatus() }
        if (toast.visible && now > toastUntil) toast.visible = false
        if (scanning) updateScan()
        scan.visible = scanning
        home.visible = homeVisible && !scanning
        tabs.visible = home.visible
        status.visible = home.visible || voiceStatus.isNotEmpty()
        dock.visible = (prefs.desktopDock || focusMode) && !homeVisible && !scanning && cinema == null && windows.isNotEmpty()
        if(!dockCustomized) { dock.targetYaw=home.targetYaw; dock.targetPitch=DragPlacement.DOCK_DEFAULT_PITCH }
        if (dock.visible && dockDirty && !(isDown && pressed?.panel===dock)) { buildDock(); dockDirty = false }
        val grabbing = isDown && pressed?.element?.grab == true && pressed?.panel!==dock
        wallAlpha += ((if (scanning) 1f else if (grabbing) 0.8f else 0f) - wallAlpha) * ease
        if (wrist.visible) {
            if (hit?.panel === wrist) wristUntil = maxOf(wristUntil, now + 2000)
            if (now > wristUntil || scanning) wrist.visible = false
        }
        for (p in listOf(home, tabs, status, toast, scan, wrist)) p.update(ease, eye)
        val dockHeld=isDown && pressed?.panel===dock
        dock.update(if(dockHeld) 0f else ease,eye,MotionPolicy.windowEase(dt,dock.visible))
        // World-space billboard: fixed feet, upright yaw, not attached to a head-relative UI panel.
        if(isDown) mascotLastInput=now
        if(v9.available){
            updateLivingV9(dt,now)
            val action=mascotDirect.tick(now,mascot.visible&&(mouse.active||!prefs.stereo)&&!options.visible&&!scanning&&!homeVisible&&(!isDown||pressed?.panel===mascot),held=isDown)
            if(action==V9DirectInteraction.Action.MENU&&!isDown)openMascotWheel()
        }else {
        mascot.visible=prefs.mascotVisible && (mascotTextures.isNotEmpty() || animationAvailable) && !scanning && cinema==null && !focusMode && !environment.isCamera
        if(mascot.visible && !mascotWorld.initialized) {
            mascotWorld.anchor(eye,home.targetYaw,prefs.mascotLeft)
            if(mascotTextures.isNotEmpty()) mascotReact(0)
        }
        if(mascot.visible && !homeVisible && !mascotWelcomed) {
            mascotWelcomed=true
            if(!mascotManual) {
                if(MascotAnimationAtlas.supports(mascotContext,MascotMotion.Clip.GREET)) playMascot(MascotMotion.Clip.GREET,automatic=true)
                else if(mascotTextures.isNotEmpty()) mascotReact(3,2200L)
            }
        }
        if(mascot.visible && mascot.elements.isEmpty() && animationAvailable) {
            val first=MascotMotion.Clip.entries.firstOrNull { MascotAnimationAtlas.supports(mascotContext,it) }
            if(first!=null) { playMascot(first,automatic=true);playingClip=null;showAnimationFrame(0) }
        }
        val mascotQuiet=mascot.visible && !homeVisible && !options.visible && !isDown && now-mascotLastInput>=MascotRoutine.QUIET_MS
        if(prefs.mascotRoutine && !mascotManual && playingClip==null && mascotUntil==0L) {
            mascotRoutine.tick((dt*1000).toLong(),mascotQuiet) { clip ->
                MascotAnimationAtlas.supports(mascotContext,clip) && (clip!=MascotMotion.Clip.WALK || mascotPathClear())
            }?.let { playMascot(it,automatic=true) }
        }
        if(mascot.visible && !options.visible && !isDown) playingClip?.let { clip ->
            animationElapsed+=dt.coerceIn(0f,.1f)*1000f
            val t=animationElapsed.toLong()
            if(clip==MascotMotion.Clip.WALK) {
                mascotWorld.walk(t)
                showAnimationFrame(((t/clip.stepMs)%MascotMotion.FRAMES).toInt())
                if(t>=MascotWorld.WALK_MS) { playingClip=null; mascotReact(0) }
            } else {
                showAnimationFrame(MascotRoutine.frame(clip,t,mascotAutomaticClip))
                if(t>=MascotRoutine.duration(clip,mascotAutomaticClip)) { playingClip=null;mascotReact(0) }
            }
        }
        if(mascotUntil>0L && now>=mascotUntil) mascotReact(0)
        if(mascotWorld.initialized) {
            mascotWorld.position(mascot.targetPos)
            mascot.targetYaw=deg(atan2(eye[0]-mascot.targetPos[0],eye[2]-mascot.targetPos[2]))
            mascot.targetPitch=0f
            mascot.settle();mascot.update(1f,eye,MotionPolicy.windowEase(dt,mascot.visible))
            mascotShadow.targetPos[0]=mascot.pos[0];mascotShadow.targetPos[1]=mascotWorld.floor+.012f;mascotShadow.targetPos[2]=mascot.pos[2]
            mascotShadow.visible=mascot.visible && mascot.elements.isNotEmpty()
            mascotShadow.settle();mascotShadow.update(1f,eye,MotionPolicy.windowEase(dt,mascotShadow.visible))
        }
        }
        for (w in windows) {
            w.panel.visible = FocusPolicy.visible(w.minimized,homeVisible,scanning,w.monitorSlot,cinema?.monitorSlot ?: 0,focusMode,focused?.monitorSlot ?: 0)
            val captured=isDown && pressed?.panel===w.panel
            val hold=MotionPolicy.holdPose(mouse.active,captured,pressed?.element?.grab==true,pressed?.element?.corner==true)
            val geometryEase=if(hold) 0f else if(captured) MotionPolicy.ease(dt,16f) else ease
            w.panel.update(geometryEase,eye,MotionPolicy.windowEase(dt,w.panel.visible))
            val chromeState=WindowChrome.state(w===focused && !homeVisible && !w.minimized,
                arcMode && cinema==null && !w.minimized,
                gestureMoved && groupStart.any { it.window===w },
                snapWindow===w || pendingSnap?.neighbor==w.monitorSlot)
            for(e in w.panel.elements) {
                if(e.chromeIndicator) WindowChrome.indicatorColor(chromeState,e.color)
                else if(e.grab && e.mode==Shaders.SOLID && e.h>.10f) WindowChrome.titleColor(chromeState,e.color)
            }
            val showChrome=SpatialStyle.chromeVisible(w===focused || w===cinema, isDown && pressed?.panel===w.panel)
            val chromeEase=MotionPolicy.ease(dt,MotionPolicy.CHROME_RATE)
            for(e in w.panel.elements) if(e.secondaryChrome) e.alpha=MotionPolicy.opacity(e.alpha,showChrome,chromeEase)
            val priority = w.panel.visible && (w===focused || w===cinema || hit?.element?.window===w || pressed?.panel===w.panel)
            val interval=MonitorBudget.intervalMs(prefs.adaptiveMonitors,w.panel.visible,priority,thermal.level.ordinal,deviceMemory.low)
            w.updateTexture(now,interval)
            w.panel.elements.firstOrNull { it.window != null }?.let {
                it.alpha=MotionPolicy.opacity(it.alpha,w.hasFrame && w.hadContent,MotionPolicy.ease(dt,MotionPolicy.CONTENT_RATE))
            }
        }
        if(text.needsTrim && (lastTextTrimAt<0L || now-lastTextTrimAt>=1000L)) {
            lastTextTrimAt=now
            val pinned=mutableSetOf<Int>()
            val all=listOf(home,tabs,status,dock,options,navigationHud,heatHud,toast,scan,wrist,recoveryPanel)+windows.map { it.panel }
            all.forEach { p -> p.elements.forEach { e -> if(e.tex!=0) pinned.add(e.tex); if(e.front!=0) pinned.add(e.front) } }
            text.trim(pinned)
        }
        updateRecoveryPanel(now, ease)
        updateHeatHud(ease)
        updateNavigationHud(now,ease)
        if (options.visible) { refreshControlCenter(now); options.update(1f,eye) }

        hit = pick()
        if (isDown) { if (!mouseClickHeld) drag() } else updateMouseHover()
        updateEmotePreview(now)
        updateDwell(dt)
        val over = hit?.element
        for (p in panels()) for (e in p.elements) {
            val target = if (e === over && (e.onClick != null || e.grab || e.corner)) 1f else 0f
            e.hover += (target - e.hover) * ease
            e.press += ((if (isDown && pressed?.element === e) 1f else 0f) - e.press) * ease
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
            glUniform1f(program["uFade"], environment.light)
        }
        if (wallAlpha > 0.02f) drawWalls(viewProj)
        Gl.bind(0, environment.texture)
        if(mascotShadow.alpha>.01f) for(e in mascotShadow.elements) drawElement(mascotShadow,e)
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
        // Mouse UI feedback must not move the target or shrink its hit area.
        val scale = if (mouse.active || panel===mascot) 1f else 1f - e.press * 0.05f
        val lift=if(mouse.active) 0f else e.lift*e.hover
        place(panel.matrix, e.x, e.y, e.z + lift * 0.6f, scale)
        if(panel===mascot && (if(v9.available)living.mirrored else playingClip==MascotMotion.Clip.WALK && mascotWorld.walkingLeft)) Matrix.scaleM(model,0,-1f,1f,1f)
        glUniformMatrix4fv(program["uModel"], 1, false, model, 0)
        glUniform1i(program["uMode"], e.mode)
        glUniform2f(program["uSize"], e.w, e.h)
        glUniform1f(program["uPad"], if (e.mode == Shaders.SHADOW) VisualHarmony.SHADOW_PAD else 0.006f)
        glUniform1f(program["uRadius"], e.radius)
        glUniform1f(program["uAlpha"], alpha)
        val stableFeedback=e.mode==Shaders.SOLID && e.onClick!=null && !e.corner
        glUniform1f(program["uHover"], if(stableFeedback) 0f else e.hover)
        if (e.corner) glUniform4f(program["uColor"], .08f+e.hover*.12f, .19f+e.hover*.25f, .26f+e.hover*.32f, .98f)
        else if(stableFeedback) {
            val f=SpatialStyle.feedback(e.hover,e.press)
            glUniform4f(program["uColor"],SpatialStyle.shade(e.color[0],f),SpatialStyle.shade(e.color[1],f),SpatialStyle.shade(e.color[2],f),e.color[3])
        } else if(panel===mascot&&v9.available&&mouse.active)glUniform4f(program["uColor"],1f,1f,1f,1f)
        else glUniform4fv(program["uColor"], 1, e.color, 0)
        val h = hit
        if (h != null && h.element === e) glUniform2f(program["uHit"], h.x, h.y)
        else glUniform2f(program["uHit"],0f,0f)
        if (e.window != null) {
            glUniformMatrix4fv(program["uTexM"], 1, false, e.window!!.texMatrix, 0)
            Gl.bind(1, e.tex, GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
        } else if (e.tex != 0) {
            Gl.bind(1, e.tex)
        }
        if(panel===mascot&&v9.available&&mascotTransition.active&&mascotTransition.previous!=e.tex){
            // Composite at the identical floor pivot; preserve the outgoing mirror.
            val blend=mascotTransition.mix
            place(panel.matrix,e.x,e.y,e.z,1f)
            if(mascotTransition.mirrored)Matrix.scaleM(model,0,-1f,1f,1f)
            glUniformMatrix4fv(program["uModel"],1,false,model,0)
            glUniform1f(program["uAlpha"],alpha*(1f-blend))
            Gl.bind(1,mascotTransition.previous);drawUnit()
            place(panel.matrix,e.x,e.y,e.z,1f)
            if(living.mirrored)Matrix.scaleM(model,0,-1f,1f,1f)
            glUniformMatrix4fv(program["uModel"],1,false,model,0)
            glUniform1f(program["uAlpha"],alpha*blend)
            Gl.bind(1,e.tex)
        }
        drawUnit()
        if (e.front != 0) {
            place(panel.matrix, e.x, e.y, e.z + 0.004f + lift, scale * (if(mouse.active) 1f else 1f + 0.05f * e.hover))
            glUniformMatrix4fv(program["uModel"], 1, false, model, 0)
            glUniform1f(program["uHover"], 0f)
            Gl.bind(1, e.front)
            drawUnit()
        }
    }

    private fun drawPointer() {
        if (!pointerActive) return
        val depth=if(mouseClickHeld && !mouseDragOccurred) hypot(hypot(mouseAnchor[0]-eye[0],mouseAnchor[1]-eye[1]),mouseAnchor[2]-eye[2]) else hit?.t ?: 2f
        val t=depth*(if(mouse.active) .995f else .97f)
        billboard(ray, t)
        quad.use()
        glUniformMatrix4fv(quad["uModel"], 1, false, model, 0)
        glUniform1f(quad["uPad"], 0.004f)
        glUniform1f(quad["uHover"], 0f)
        glUniform1f(quad["uAlpha"], 1f)
        val mascotHit=hit?.takeIf{it.panel===mascot}
        val zone=mascotHit?.let{mascotDirect.zone(it.x/V9LibraryGeometry.WIDTH,it.y/V9LibraryGeometry.HEIGHT,living.mirrored)}?:V9DirectInteraction.Zone.OTHER
        val feedback=V9InteractionFeedback.target(prefs.mascotFeedback&&v9.available&&(mouse.active||directTouch),
            mascotHit!=null&&!options.visible,pressed?.panel===mascot&&isDown&&gestureMoved,living.key=="idle",zone)
        when(feedback){
            V9InteractionFeedback.Target.FACE->glUniform4f(quad["uColor"],1f,.76f,.45f,.95f)
            V9InteractionFeedback.Target.HAND->glUniform4f(quad["uColor"],.48f,.88f,.80f,.95f)
            V9InteractionFeedback.Target.AFFECTION->glUniform4f(quad["uColor"],1f,.60f,.76f,.95f)
            V9InteractionFeedback.Target.MOVE->glUniform4f(quad["uColor"],.40f,.85f,1f,.96f)
            V9InteractionFeedback.Target.MENU->glUniform4f(quad["uColor"],.82f,.91f,1f,.95f)
            V9InteractionFeedback.Target.NONE->{
        if (isDown && gestureMoved) glUniform4f(quad["uColor"], 0.40f, 0.85f, 1f, 0.96f)
        else if (recovery.active && !mouse.active) glUniform4f(quad["uColor"], 1f, 0.76f, 0.35f, 0.95f)
        else glUniform4f(quad["uColor"], 1f, 1f, 1f, 0.85f)
            }
        }
        val size = t * if(feedback!=V9InteractionFeedback.Target.NONE) .017f else if (mouse.active) .013f else if (isDown) .009f else .013f
        glUniform1i(quad["uMode"], Shaders.SOLID)
        glUniform2f(quad["uSize"], size, size)
        glUniform1f(quad["uRadius"], size / 2)
        drawUnit()
        if(feedback!=V9InteractionFeedback.Target.NONE){
            glUniform1i(quad["uMode"],Shaders.RING)
            val radius=t*if(feedback==V9InteractionFeedback.Target.MOVE).055f else .038f
            glUniform2f(quad["uSize"],radius,radius)
            glUniform1f(quad["uParam"],1f)
            glUniform1f(quad["uAlpha"],.72f)
            drawUnit()
            glUniform1f(quad["uAlpha"],1f)
        }
        val ring = if (mouse.active || mousePresent) 0f else if (recovery.active) dwell else if (handSeen) closeness.coerceAtLeast(0.01f) else if (dwell > 0.12f) dwell else 0f
        if (ring > 0f) {
            glUniform1i(quad["uMode"], Shaders.RING)
            glUniform2f(quad["uSize"], t * 0.042f, t * 0.042f)
            glUniform1f(quad["uParam"], ring)
            drawUnit()
        }
        if (handSeen && !mousePresent && !mouse.active && !recovery.active) drawFingertips(t)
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
        const val PER_PAGE = LauncherGrid.CAPACITY
        const val MAX_WINDOWS = 3
        private val DWELL_COS = cos(rad(1.3f))

        fun slot(i:Int):Pair<Float,Float> = LauncherGrid.slot(i)

        private fun deg(r: Float) = (r * 180.0 / PI).toFloat()
        private fun rad(d: Float) = (d * PI / 180.0).toFloat()
        private fun angle(d: Float) = ((d + 540f) % 360f + 360f) % 360f - 180f
    }
}
