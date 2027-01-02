package dev.kurucan.vision

/** Stable first-level navigation; each category fits one spatial menu page. */
object DesktopMenu {
    enum class Action(val title:String) {
        CHAT("ChatGPT · abrir"), BRING("Trazer janela para cá"), WINDOWS("Janelas e tarefas"),
        SEARCH("Buscar comandos"), MINERVA("Minerva · Personagem"), SYSTEM("Sistema e aplicativos"),
        CENTER("Central de controle"), APPS("Aplicativos"), SETTINGS("Configurações"),
        LENSES("Leitura e lentes"), PERFORMANCE("Desempenho e RAM"),
        RECENT("Tarefas recentes"), ORGANIZE("Organizar telas"),
        GROUP("Agrupar telas"), FOCUS("Modo concentração"), PRESETS("Presets de trabalho"),
        LOCATE("Localizar e trazer telas"), LAYOUT("Layout e espaços"),
        ERGONOMICS("Ergonomia do grupo"), DEPTH("Distância do grupo"), SNAP("Encaixe magnético"),
        SAVED("Espaços salvos")
    }
    val root=listOf(Action.MINERVA,Action.CHAT,Action.BRING,Action.WINDOWS,Action.SYSTEM)
    val system=listOf(Action.SEARCH,Action.CENTER,Action.APPS,Action.SETTINGS,Action.LENSES,Action.PERFORMANCE)
    val organize=listOf(Action.GROUP,Action.FOCUS,Action.PRESETS,Action.LOCATE,Action.LAYOUT)
    fun layout(grouped:Boolean)=if(grouped) listOf(Action.ERGONOMICS,Action.DEPTH,Action.SNAP,Action.SAVED)
        else listOf(Action.SNAP,Action.SAVED)
    val windowTail=listOf(Action.RECENT,Action.ORGANIZE)
}
