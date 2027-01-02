package dev.kurucan.vision

import java.util.Locale

/** Read-only system readings. Unknown values are never presented as zero. */
object ControlCenterModel {
    fun battery(percent:Int)=if(percent in 0..100) "$percent%" else "—"
    fun memory(info:DeviceMemory):String =
        if(!info.known) "Aguardando leitura" else String.format(Locale.US,"%.1f / %.1f GiB",
            info.available.coerceIn(0L,info.total)/1073741824.0,info.total/1073741824.0)
    fun renderMode(mode:Int)=listOf("Auto","Nitidez","Economia")[mode.coerceIn(0,2)]
    fun nextMode(mode:Int)=(mode.coerceIn(0,2)+1)%3
    fun thermal(level:Int)=listOf("Normal","Morno","Quente","Crítico")[level.coerceIn(0,3)]
    fun monitorState(minimized:Boolean,active:Boolean,isolated:Boolean)=when {
        minimized -> "Min."
        active -> "Ativo"
        isolated -> "Oculto"
        else -> "Aberto"
    }
}
