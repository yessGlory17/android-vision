package dev.kurucan.vision

object ChatBrowser {
    const val URL = "https://chatgpt.com/"
    val packages = listOf("com.android.chrome", "com.sec.android.app.sbrowser", "org.mozilla.firefox", "com.microsoft.emmx", "com.brave.browser")
    fun allowed(pkg: String) = pkg in packages
}
