package dev.kurucan.vision

/** Feedback colors describe the target, not the character texture. */
object V9InteractionFeedback{
    enum class Target { NONE, MENU, FACE, HAND, AFFECTION, MOVE }
    fun target(enabled:Boolean,hover:Boolean,drag:Boolean,idle:Boolean,zone:V9DirectInteraction.Zone):Target{
        if(!enabled)return Target.NONE
        if(drag)return Target.MOVE
        if(!hover)return Target.NONE
        if(!idle)return Target.MENU
        return when(zone){
            V9DirectInteraction.Zone.FACE->Target.FACE
            V9DirectInteraction.Zone.HAND_AREA->Target.HAND
            V9DirectInteraction.Zone.BODY->Target.AFFECTION
            V9DirectInteraction.Zone.OTHER->Target.MENU
        }
    }
}
