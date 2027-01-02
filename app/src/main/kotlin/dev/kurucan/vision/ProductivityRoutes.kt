package dev.kurucan.vision

/** Local planning only. An app/display route is not an authenticated ChatGPT session. */
object ProductivityRoutes {
    const val NATIVE="com.openai.chatgpt"
    enum class State { RESTORE, OPEN, FULL }
    data class Route(val component:String,val state:State)
    fun packageOf(component:String)=component.substringBefore('/')
    fun supported(component:String)=packageOf(component)==NATIVE || ChatBrowser.allowed(packageOf(component))
    fun role(slot:Int)=when(slot) { 1 -> "Pesquisa"; 2 -> "Produção"; 3 -> "Revisão"; else -> "Monitor" }
    fun routes(installed:List<String>,running:List<String>,limit:Int=3):List<Route> {
        val candidates=(running+installed).filter(::supported).distinctBy(::packageOf)
        return candidates.map { component ->
            val existing=running.firstOrNull { packageOf(it)==packageOf(component) }
            Route(existing?:component,when {
                existing!=null -> State.RESTORE
                running.size>=limit -> State.FULL
                else -> State.OPEN
            })
        }.sortedBy { if(it.state==State.RESTORE) 0 else if(packageOf(it.component)==NATIVE) 1 else 2 }
    }
}
