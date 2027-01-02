package dev.kurucan.vision

/** Actual actor state, not a prediction of emotion or user intent. */
object V9PresenceStatus {
    fun title(phase:V9Behavior.Phase,clip:String,manual:Boolean,dance:Boolean,following:Boolean,approaching:Boolean,resting:Boolean):String=when{
        phase==V9Behavior.Phase.WALK&&approaching->"Aproximando"
        phase==V9Behavior.Phase.WALK->"Caminhando"
        phase==V9Behavior.Phase.STAND->"Levantando"
        clip=="talk"->"Falando"
        clip=="think"->"Atenta"
        phase==V9Behavior.Phase.SIT_DOWN->"Sentando"
        resting->"Recuperando energia"
        dance->"Dançando"
        phase==V9Behavior.Phase.HOLD||phase==V9Behavior.Phase.SEATED->"Sentada"
        manual->"Controle manual"
        following->"Acompanhando"
        phase==V9Behavior.Phase.ACTION->"Animando"
        else->"Em repouso"
    }
}
