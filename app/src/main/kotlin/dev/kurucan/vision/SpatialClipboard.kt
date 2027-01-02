package dev.kurucan.vision

/** Explicit, session-only text staging. Never reads Android clipboard on its own. */
class SpatialClipboard {
    data class Entry(val id:Long,val text:String)
    private val items=mutableListOf<Entry>()
    private var nextId=1L
    fun entries():List<Entry> = items.toList()
    fun get(id:Long):Entry? = items.firstOrNull { it.id==id }
    fun add(text:String):Boolean {
        if(text.isBlank() || text.length>MAX_LENGTH) return false
        val old=items.firstOrNull { it.text==text }
        if(old!=null) items.remove(old)
        items.add(0,old?:Entry(nextId++,text))
        while(items.size>MAX_ITEMS) items.removeAt(items.lastIndex)
        return true
    }
    fun remove(id:Long) { items.removeAll { it.id==id } }
    fun clear() { items.clear() }
    companion object {
        const val MAX_ITEMS=5
        const val MAX_LENGTH=16384
    }
}
