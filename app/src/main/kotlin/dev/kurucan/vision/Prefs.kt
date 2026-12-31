package dev.kurucan.vision

import android.content.Context
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** The app's own preferences; system settings are never touched. */
class Prefs(context: Context) {
    private val store = context.applicationContext.getSharedPreferences("vision", Context.MODE_PRIVATE)

    var speakAnswers by bool("speakAnswers", false)
    var speechRate by int("speechRate", 100, 75..125)
    var desktopDock by bool("desktopDock", true)
    var stereo by bool("stereo", true)
    var dwell by bool("dwell", false)
    var hands by bool("hands", false)
    /** Scan the room on entry so windows stay fixed in the room. */
    var room by bool("room", true)
    /** On: the pointer follows the hand. Off: the gazed point is selected and the hand only clicks. */
    var handPointer by bool("handPointer", true)
    var environment by int("environment", 0, 0..3)
    /** Small menu that opens when the palm faces the user. */
    var wristMenu by bool("wristMenu", true)
    /** When on, a flat (undistorted) demo video is recorded during the VR session. */
    var demo by bool("demo", false)
    /** Virtual environment blended into the real world (0 Lake, 1 Moon, 2 Dunes). */
    var blendKind by int("blendKind", 0, 0..2)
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
