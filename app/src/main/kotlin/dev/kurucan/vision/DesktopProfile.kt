package dev.kurucan.vision

/** Desktop probe with system decorations; not a claim that Samsung DeX is running. */
object DesktopProfile {
    const val COMPONENT = "minerva.desktop/Bridge"
    const val WIDTH = 1920
    const val HEIGHT = 1080
    const val DPI = 284
    fun flags(sdk: Int): Int {
        val base = (1 shl 0) or (1 shl 1) or (1 shl 6) or (1 shl 7) or (1 shl 8) or
            (1 shl 10) or (1 shl 13)
        // Android 17's desktop opt-in replaces old own-content/decorations flags.
        val desktop = if (sdk >= 37) (1 shl 17) else (1 shl 3) or (1 shl 9)
        val focus = if (sdk >= 34) (1 shl 14) or (1 shl 15) else 0
        // Do not request ALWAYS_UNLOCKED: preserve normal lock-screen policy.
        return base or desktop or (1 shl 11) or focus
    }
    fun supported(sdk: Int) = sdk >= 36
}
