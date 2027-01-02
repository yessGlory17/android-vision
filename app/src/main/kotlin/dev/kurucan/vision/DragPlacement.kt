package dev.kurucan.vision

/** Preserve window scale and facing offsets while moving the center along a viewing sphere. */
object DragPlacement {
    const val DOCK_DEFAULT_PITCH=-25f
    data class Bearing(val yaw:Float,val pitch:Float)
    fun dock(startYaw:Float,startPitch:Float,deltaYaw:Float,deltaPitch:Float)=
        Bearing(SpatialGesture.angle(startYaw+deltaYaw),(startPitch+deltaPitch).coerceIn(-55f,45f))
    fun windowFacing(initialFacing:Float,initialBearing:Float,nextBearing:Float)=
        SpatialGesture.angle(initialFacing+SpatialGesture.angle(nextBearing-initialBearing))
    fun windowPitch(initialFacing:Float,initialBearing:Float,nextBearing:Float)=
        (initialFacing+nextBearing-initialBearing).coerceIn(-75f,75f)
}
