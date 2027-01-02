package dev.kurucan.vision

/** Local tools run only for explicit user commands; model output never executes tools. */
object V9AgentTools {
    fun command(raw:String):String? = if(V9VoiceSequence.parse(raw)!=null)raw else single(raw)
    fun single(raw:String):String? {
        val text=VoiceCommand.normalize(raw)
        if(V9VoiceCommand.parse(raw)==V9VoiceCommand.Action.PRESENCE_STATUS)return raw
        val parsed=VoiceCommand.parse(raw)
        if(parsed.kind==VoiceCommand.Kind.WEB_SEARCH)return raw
        if(parsed.kind in setOf(VoiceCommand.Kind.DEVICE_STATUS,VoiceCommand.Kind.HEAT_STATUS,VoiceCommand.Kind.BATTERY_STATUS))return raw
        if(text.length>160||Regex("\\b(nao|nunca|como|porque|quando|se|depois|e)\\b").containsMatchIn(text))return null
        if(V9VoiceCommand.parse(raw)!=null)return raw
        val cmd=VoiceCommand.parse(raw)
        return when(cmd.kind){
            VoiceCommand.Kind.OPEN,VoiceCommand.Kind.AUTOMATION,VoiceCommand.Kind.APP_GUIDANCE,VoiceCommand.Kind.SUGGEST_LAYOUT,VoiceCommand.Kind.SMART_LAYOUT,VoiceCommand.Kind.SAVE_CHECKPOINT,VoiceCommand.Kind.RESTORE_CHECKPOINT,VoiceCommand.Kind.APPLY_PRESET,VoiceCommand.Kind.UNDO_PRESET,VoiceCommand.Kind.RESTORE_ROUTINE,VoiceCommand.Kind.SAVE_ROUTINE,VoiceCommand.Kind.MEDIA_PLAY,VoiceCommand.Kind.MEDIA_PAUSE,VoiceCommand.Kind.MEDIA_NEXT,VoiceCommand.Kind.MEDIA_PREVIOUS,VoiceCommand.Kind.DEVICE_STATUS,VoiceCommand.Kind.BATTERY_STATUS,VoiceCommand.Kind.HEAT_STATUS,VoiceCommand.Kind.LOCATE_APP,VoiceCommand.Kind.LIST_WINDOWS,VoiceCommand.Kind.RECALL_MONITOR,VoiceCommand.Kind.RECALL_APP,VoiceCommand.Kind.FOCUS_ON,VoiceCommand.Kind.FOCUS_OFF,VoiceCommand.Kind.GROUP_ON,VoiceCommand.Kind.GROUP_OFF,VoiceCommand.Kind.RECALL_DOCK,VoiceCommand.Kind.RECALL_WINDOW,VoiceCommand.Kind.FOCUS_MONITOR,VoiceCommand.Kind.MINIMIZE_MONITOR,VoiceCommand.Kind.MINIMIZE,VoiceCommand.Kind.FOCUS_APP,VoiceCommand.Kind.GATHER,VoiceCommand.Kind.RECENTER,
            VoiceCommand.Kind.CINEMA_ON,VoiceCommand.Kind.CINEMA_OFF,VoiceCommand.Kind.BIGGER,
            VoiceCommand.Kind.SMALLER,VoiceCommand.Kind.NEARER,VoiceCommand.Kind.FARTHER,
            VoiceCommand.Kind.VOLUME_UP,VoiceCommand.Kind.VOLUME_DOWN,VoiceCommand.Kind.SETTINGS,
            VoiceCommand.Kind.HOME->raw
            VoiceCommand.Kind.ENVIRONMENT->if(cmd.argument in listOf("praia","cinema","loft"))raw else null
            else->null
        }
    }
}
