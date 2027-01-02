package dev.kurucan.vision
import org.json.JSONObject

/** Explicit opt-in metadata only. Never captures pixels, app names, camera or microphone. */
data class V9SpatialContext(val environment:String,val monitors:Int,val cinema:Boolean,val media:Boolean){
    fun json()=JSONObject().put("environment",environment).put("monitors",monitors.coerceIn(0,3)).put("cinema",cinema).put("media",media)
}
