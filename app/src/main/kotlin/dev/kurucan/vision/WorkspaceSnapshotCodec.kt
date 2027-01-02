package dev.kurucan.vision

import org.json.JSONArray
import org.json.JSONObject

object WorkspaceSnapshotCodec {
    fun encode(snapshot:WorkspaceSnapshot):String {
        require(snapshot.valid())
        val items=JSONArray()
        snapshot.monitors.sortedBy { it.slot }.forEach { m ->
            val p=m.placement
            items.put(JSONObject().put("app",p.component).put("yaw",p.yaw.toDouble())
                .put("pitch",p.pitch.toDouble()).put("distance",p.distance.toDouble())
                .put("width",p.width).put("height",p.height).put("size",p.size.toDouble())
                .put("minimized",p.minimized).put("slot",m.slot).put("scale",m.scale.toDouble())
                .put("facingYaw",m.facingYaw.toDouble()).put("facingPitch",m.facingPitch.toDouble())
                .put("chatWeb",m.chatWeb))
        }
        return JSONObject().put("version",2).put("monitors",items).put("focus",snapshot.focusedSlot)
            .put("arc",snapshot.arc).put("arcYaw",snapshot.arcYaw.toDouble())
            .put("arcPitch",snapshot.arcPitch.toDouble()).put("arcBend",snapshot.arcBend)
            .put("arcTilt",snapshot.arcTilt.toDouble()).toString()
    }
    fun decode(raw:String?):WorkspaceSnapshot? = runCatching {
        if(raw==null || raw.length>16384) return null
        val obj=JSONObject(raw)
        require(obj.getInt("version")==2)
        val array=obj.getJSONArray("monitors")
        require(array.length() in 1..3)
        val items=List(array.length()) { i ->
            val e=array.getJSONObject(i)
            val p=WindowPlacement(e.getString("app"),e.getDouble("yaw").toFloat(),e.getDouble("pitch").toFloat(),
                e.getDouble("distance").toFloat(),e.getInt("width"),e.getInt("height"),e.getDouble("size").toFloat(),
                e.getBoolean("minimized"))
            SavedMonitor(p,e.getInt("slot"),e.getDouble("scale").toFloat(),e.getDouble("facingYaw").toFloat(),
                e.getDouble("facingPitch").toFloat(),e.getBoolean("chatWeb"))
        }
        WorkspaceSnapshot(items,obj.getInt("focus"),obj.getBoolean("arc"),obj.getDouble("arcYaw").toFloat(),
            obj.getDouble("arcPitch").toFloat(),obj.optInt("arcBend",-1),
            obj.optDouble("arcTilt",obj.getDouble("arcPitch")).toFloat()).also { require(it.valid()) }
    }.getOrNull()
}
