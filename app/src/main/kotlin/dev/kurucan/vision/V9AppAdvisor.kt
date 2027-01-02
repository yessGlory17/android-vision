package dev.kurucan.vision

/** Contextual guidance from package identity only, never from app content. */
object V9AppAdvisor {
    fun commands(pkg:String):List<String> = when(pkg.lowercase(java.util.Locale.ROOT)){
        "com.spotify.music"->listOf("Pause a música","Retome a música","Próxima música","Música anterior")
        "com.google.android.youtube","com.netflix.mediaclient","org.videolan.vlc"->listOf("Modo entretenimento","Pause a música","Retome a música")
        in ChatBrowser.packages->listOf("Pesquise por tecnologia","Modo leitura","Aumente a janela")
        else->listOf("Traga a janela atual para mim","Minimize a janela atual","Sugira um layout")
    }
}
