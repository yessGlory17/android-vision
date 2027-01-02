package dev.kurucan.vision

/** Search text is encoded as data, never as a shell command or arbitrary URL. */
object V9WebSearch {
    fun url(query:String):String?{
        val clean=query.trim()
        if(clean.isEmpty()||clean.length>160||clean.any{it.isISOControl()})return null
        return "https://www.google.com/search?q="+java.net.URLEncoder.encode(clean,"UTF-8")
    }
}
