package dev.kurucan.vision

import org.json.JSONArray
import org.json.JSONObject

object WorkspaceCodec {
    fun encode(entries: List<WindowPlacement>): String {
        val array = JSONArray()
        entries.filter { it.valid() }.distinctBy { it.component }.take(3).forEach {
            array.put(JSONObject().put("app", it.component).put("yaw", it.yaw.toDouble()).put("pitch", it.pitch.toDouble())
                .put("distance", it.distance.toDouble()).put("width", it.width).put("height", it.height)
                .put("size", it.size.toDouble()).put("minimized", it.minimized))
        }
        return array.toString()
    }
    fun decode(raw: String?): List<WindowPlacement> = runCatching {
        if (raw == null || raw.length > 8192) return emptyList()
        val array = JSONArray(raw)
        require(array.length() <= 3)
        List(array.length()) { index ->
            val e = array.getJSONObject(index)
            WindowPlacement(e.getString("app"), e.getDouble("yaw").toFloat(), e.getDouble("pitch").toFloat(),
                e.getDouble("distance").toFloat(), e.getInt("width"), e.getInt("height"), e.getDouble("size").toFloat(),
                e.getBoolean("minimized"))
        }.also { require(it.all(WindowPlacement::valid) && it.distinctBy { entry -> entry.component }.size == it.size) }
    }.getOrDefault(emptyList())
}
