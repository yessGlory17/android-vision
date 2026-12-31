package dev.kurucan.vision

/** Stable dock prioritizes actual open windows, then installed productivity shortcuts. */
object DesktopDock {
    private val favorites = listOf(
        "com.openai.chatgpt", "com.android.chrome", "com.sec.android.app.sbrowser",
        "com.whatsapp", "com.google.android.gm", "com.google.android.youtube",
        "com.sec.android.app.myfiles", "com.google.android.apps.docs"
    )
    fun select(installed: List<String>, running: List<String>, limit: Int = 5): List<String> {
        val available = installed.distinct()
        val result = LinkedHashSet<String>()
        result.addAll(running)
        favorites.forEach { pkg ->
            if (result.none { it.substringBefore('/') == pkg }) {
                available.firstOrNull { it.substringBefore('/') == pkg }?.let(result::add)
            }
        }
        return result.take(limit.coerceAtLeast(0))
    }
}
