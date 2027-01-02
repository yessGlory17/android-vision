package dev.kurucan.vision

/** Session-only MRU by window identity, never a reusable monitor number. */
class RecentMonitors<T:Any> {
    private val order=mutableListOf<T>()
    fun touch(window:T) {
        remove(window)
        order.add(0,window)
    }
    fun remove(window:T) { order.removeAll { it===window } }
    fun ordered(live:List<T>):List<T> {
        order.removeAll { old -> live.none { it===old } }
        return order.toList()+live.filter { w -> order.none { it===w } }
    }
    fun previous(active:T?,live:List<T>,eligible:(T)->Boolean):T? =
        ordered(live).firstOrNull { it!==active && eligible(it) }
}
