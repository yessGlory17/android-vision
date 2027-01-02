package dev.kurucan.vision

/** Geometry in panel-local meters. Content coordinates and input mapping are unchanged. */
object WindowChrome {
    const val TITLE_H=.135f
    const val TITLE_GAP=.012f
    const val MIN_TITLE_W=.60f
    const val TITLE_BUTTON=.105f
    const val TOOLBAR_W=.94f
    const val CORNER_SIZE=.14f
    const val CORNER_PAD=.018f
    const val CORNER_OFFSET=.095f
    enum class State { INACTIVE, GROUP, ACTIVE, MOVING, SNAP }
    fun state(active:Boolean,group:Boolean,moving:Boolean,snap:Boolean)=when {
        snap -> State.SNAP
        moving -> State.MOVING
        active -> State.ACTIVE
        group -> State.GROUP
        else -> State.INACTIVE
    }
    fun titleY(height:Float)=height/2+TITLE_GAP+TITLE_H/2
    fun titleWidth(width:Float)=maxOf(width,MIN_TITLE_W)
    fun cornerX(width:Float)=width/2+CORNER_OFFSET
    fun controlX(index:Int):Float {
        require(index in 0..6)
        return listOf(-.385f,-.265f,-.145f,-.005f,.115f,.255f,.375f)[index]
    }
    fun titleColor(state:State,c:FloatArray) {
        c[0]=.055f; c[1]=.070f; c[2]=.088f
        if(state==State.ACTIVE || state==State.MOVING) { c[0]=.085f;c[1]=.135f;c[2]=.175f }
        if(state==State.SNAP) { c[0]=.065f;c[1]=.15f;c[2]=.12f }
    }
    fun indicatorColor(state:State,c:FloatArray) {
        when(state) {
            State.INACTIVE -> {c[0]=.42f;c[1]=.49f;c[2]=.55f}
            State.GROUP -> {c[0]=.46f;c[1]=.62f;c[2]=.72f}
            State.ACTIVE -> {c[0]=.47f;c[1]=.79f;c[2]=.95f}
            State.MOVING -> {c[0]=.65f;c[1]=.87f;c[2]=1f}
            State.SNAP -> {c[0]=.42f;c[1]=.88f;c[2]=.64f}
        }
    }
}
