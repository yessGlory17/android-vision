package dev.kurucan.vision

import android.content.Context
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** The app's own preferences; system settings are never touched. */
class Prefs(context: Context) {
    private val store = context.applicationContext.getSharedPreferences("vision", Context.MODE_PRIVATE)

    var speakAnswers by bool("speakAnswers", false)
    var continuousDialogue by bool("continuousDialogue", false)
    var fishSpeech by bool("fishSpeech", false)
    var speechRate by int("speechRate", 100, 75..125)
    var desktopDock by bool("desktopDock", true)
    var mascotVisible by bool("mascotVisible", true)
    var mascotLeft by bool("mascotLeft", false)
    var mascotRoutine by bool("mascotRoutine", true)
    var mascotActivityProfile by int("mascotActivityProfile",1,0..2)
    var mascotFollowDistance by int("mascotFollowDistance",1,0..2)
    var mascotFollowSidePreference by int("mascotFollowSidePreference",0,0..2)
    var mascotInitiative by bool("mascotInitiative", false)
    var assistantSpatialContext by bool("assistantSpatialContext", false)
    var mascotMusic by bool("mascotMusic", true)
    var mascotSocial by bool("mascotSocial", true)
    var mascotFeedback by bool("mascotFeedback", true)
    var mascotBehaviorMemory by bool("mascotBehaviorMemory",false)
    var mascotBehaviorAdaptation by bool("mascotBehaviorAdaptation",false)
    var mascotExpressiveVoice by bool("mascotExpressiveVoice",false)
    fun mascotBehaviorCounts():Map<String,Int> = (store.getStringSet("mascot_behavior_counts",emptySet())?:emptySet()).mapNotNull{entry->val parts=entry.split(":",limit=2);val count=parts.getOrNull(1)?.toIntOrNull();if(count!=null&&parts[0].matches(Regex("[a-z0-9_]{1,64}")))parts[0] to count.coerceIn(0,1000) else null}.toMap()
    fun recordMascotBehavior(id:String){if(mascotBehaviorMemory)store.edit().putStringSet("mascot_behavior_counts",V9BehaviorMemory.record(mascotBehaviorCounts(),id).map{(key,count)->"$key:$count"}.toSet()).apply()}
    fun clearMascotBehavior(){store.edit().remove("mascot_behavior_counts").apply()}
    var mascotExtendedWake by bool("mascotExtendedWake", false)
    fun mascotPosition(slot:Int):V9SpatialMemory.Saved? =
        V9SpatialMemory.decode(store.getString(V9SpatialMemory.key(environment,slot),null))
    fun saveMascotPosition(slot:Int,saved:V9SpatialMemory.Saved):Boolean {
        val raw=V9SpatialMemory.encode(saved)?:return false
        store.edit().putString(V9SpatialMemory.key(environment,slot),raw).apply()
        return true
    }
    fun clearMascotPosition(slot:Int){store.edit().remove(V9SpatialMemory.key(environment,slot)).apply()}
    fun mascotFavorites():Set<String> = store.getStringSet("mascot_favorites",emptySet())?.toSet()?:emptySet()
    fun saveMascotFavorites(ids:Set<String>){store.edit().putStringSet("mascot_favorites",ids.toSet()).apply()}
    fun launcherPins(): Set<String>? = store.getStringSet("minerva_pins", null)?.toSet()
    fun saveLauncherPins(pins: Set<String>) { store.edit().putStringSet("minerva_pins", pins.toSet()).apply() }
    var workspaceLayout by int("workspaceLayout", 0, 0..1)
    var magneticWindows by bool("magneticWindows", true)
    var stereo by bool("stereo", true)
    var dwell by bool("dwell", false)
    var relativeMouse by bool("relativeMouse", false)
    var hands by bool("hands", false)
    /** Scan the room on entry so windows stay fixed in the room. */
    var room by bool("room", !(android.os.Build.MANUFACTURER.equals("samsung",true) && android.os.Build.MODEL.startsWith("SM-S721",true)))
    /** On: the pointer follows the hand. Off: the gazed point is selected and the hand only clicks. */
    var handPointer by bool("handPointer", true)
    private var worldId by int("environment", 0, 0..5)
    var environment: Int
        get() = WorldCatalog.normalize(worldId)
        set(value) { worldId = WorldCatalog.normalize(value) }
    val isS24Fe = android.os.Build.MANUFACTURER.equals("samsung",true) && android.os.Build.MODEL.startsWith("SM-S721",true)
    var s24Profile by bool("s24Profile", isS24Fe)
    var renderMode by int("renderMode", 0, 0..2)
    fun applyS24Profile() {
        s24Profile = true; renderMode = 0; room = false; demo = false; showDiagnostics = true; adaptiveMonitors = true
    }
    var adaptiveMonitors by bool("adaptiveMonitors", isS24Fe)
    var showDiagnostics by bool("showDiagnostics", false)
    var visualMode by int("visualMode", 0, 0..2)
    var visualBrightness by int("visualBrightness", 100, 65..100)
    var visualWarmth by int("visualWarmth", 0, 0..20)
    fun workspace(slot: Int): List<WindowPlacement> = WorkspaceCodec.decode(store.getString("workspace_" + slot.coerceIn(0, 1), null))
    fun saveWorkspace(slot: Int, entries: List<WindowPlacement>) {
        store.edit().putString("workspace_" + slot.coerceIn(0, 1), WorkspaceCodec.encode(entries)).apply()
    }
    fun workspaceSnapshot(slot:Int):WorkspaceSnapshot? {
        if(slot==3)return store.getString("workspace_checkpoint",null)?.let{WorkspaceSnapshotCodec.decode(it)}
        if(slot !in 0..2) return null
        val raw=store.getString("workspace_v2_"+slot,null)
        if(raw!=null) return WorkspaceSnapshotCodec.decode(raw)
        return if(slot<2) WorkspaceSnapshot.legacy(workspace(slot)) else null
    }
    fun saveWorkspaceSnapshot(slot:Int,snapshot:WorkspaceSnapshot) {
        require(slot in 0..3 && snapshot.valid())
        val key=if(slot==3)"workspace_checkpoint" else "workspace_v2_"+slot
        store.edit().putString(key,WorkspaceSnapshotCodec.encode(snapshot)).apply()
    }
    var ambientLevel by int("ambientLevel", 100, 40..100)
    var beachAtmosphere by int("beachAtmosphere",0,0..2)
    var beachRain by int("beachRain",0,0..2)
    var ambientSound by bool("ambientSound",false)
    var ambientSoundVolume by int("ambientSoundVolume",40,0..100)
    /** Small menu that opens when the palm faces the user. */
    var wristMenu by bool("wristMenu", true)
    /** When on, a flat (undistorted) demo video is recorded during the VR session. */
    var demo by bool("demo", false)
    /** Virtual environment blended into the real world (0 Lake, 1 Moon, 2 Dunes). */
    var blendKind by int("blendKind", 0, 0..0)
    var ipdMm by int("ipd", 63, 54..74)
    /** Screen-to-lens distance; smaller value = wider view. */
    var lensMm by int("lens", 42, 32..60)
    var distortion by int("distortion", 100, 0..160)

    private fun bool(key: String, default: Boolean) = object : ReadWriteProperty<Prefs, Boolean> {
        override fun getValue(thisRef: Prefs, property: KProperty<*>) = store.getBoolean(key, default)
        override fun setValue(thisRef: Prefs, property: KProperty<*>, value: Boolean) =
            store.edit().putBoolean(key, value).apply()
    }

    private fun int(key: String, default: Int, range: IntRange) = object : ReadWriteProperty<Prefs, Int> {
        override fun getValue(thisRef: Prefs, property: KProperty<*>) = store.getInt(key, default).coerceIn(range)
        override fun setValue(thisRef: Prefs, property: KProperty<*>, value: Int) =
            store.edit().putInt(key, value.coerceIn(range)).apply()
    }
}
