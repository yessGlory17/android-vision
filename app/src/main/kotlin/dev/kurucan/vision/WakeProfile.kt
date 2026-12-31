package dev.kurucan.vision

import android.content.Context
import org.json.JSONArray

/** Stores only derived acoustic templates, in private app preferences. No raw recordings. */
object WakeProfile {
    private fun store(context: Context) = context.getSharedPreferences("link_wake_v1", Context.MODE_PRIVATE)
    fun load(context: Context): List<Array<FloatArray>> = runCatching {
        val root = JSONArray(store(context).getString("templates", "[]"))
        require(root.length() == 3)
        List(3) { i ->
            val frames = root.getJSONArray(i)
            require(frames.length() in 16..120)
            Array(frames.length()) { j ->
                val values = frames.getJSONArray(j)
                require(values.length() == WakeFeatures.DIM)
                FloatArray(WakeFeatures.DIM) { k -> values.getDouble(k).toFloat().also { require(it.isFinite()) } }
            }
        }.also { require(WakeFeatures.threshold(it) != null) }
    }.getOrDefault(emptyList())
    fun save(context: Context, samples: List<Array<FloatArray>>): Boolean {
        if (WakeFeatures.threshold(samples) == null) return false
        val root = JSONArray()
        samples.forEach { seq ->
            val frames = JSONArray()
            seq.forEach { frame ->
                val values = JSONArray()
                frame.forEach { values.put(it.toDouble()) }
                frames.put(values)
            }
            root.put(frames)
        }
        return store(context).edit().putString("templates", root.toString()).commit()
    }
    fun clear(context: Context) { store(context).edit().clear().commit() }
}
