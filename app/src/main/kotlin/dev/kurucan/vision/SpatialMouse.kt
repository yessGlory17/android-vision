package dev.kurucan.vision

import kotlin.math.hypot

/** A GL-thread pointer: button packets never reposition an initialized cursor. */
class SpatialMouse {
    var active = false; private set
    var x = 0f; private set
    var y = 0f; private set
    private var buttons = 0
    private var initialized = false
    private var absoluteReady = false
    private var rawX = 0f
    private var rawY = 0f
    private var pendingX = 0f
    private var pendingY = 0f
    private var pendingPixelsX = 0f
    private var pendingPixelsY = 0f
    private var boundX = .92f
    private var boundY = .78f
    var dragging = false; private set
    val primaryDown get() = buttons and 1 != 0
    val secondaryDown get() = buttons and 2 != 0
    data class Edges(val press:Boolean,val release:Boolean,val home:Boolean,val hands:Boolean,
                     val moved:Boolean=false,val dx:Float=0f,val dy:Float=0f)

    fun update(px:Float,py:Float,relative:Boolean,move:Boolean,mask:Int,
               width:Int,height:Int,stereo:Boolean,scroll:Boolean=false):Edges {
        val next = mask and 7
        if (!active && !move && next==0 && !scroll) return Edges(false,false,false,false)
        active=true
        val w=width.coerceAtLeast(1).toFloat()
        val h=height.coerceAtLeast(1).toFloat()
        val monoTan = .6494076f // tan(33 degrees), matching MONO_FOV
        boundX=if(stereo) .92f else monoTan*w/h
        boundY=if(stereo) .78f else monoTan
        val rising=next and buttons.inv()
        val falling=buttons and next.inv()
        val press=rising and 1 != 0
        val release=falling and 1 != 0
        val previousX=x; val previousY=y
        // Capture/absolute transitions rebase once instead of jumping to a new coordinate origin.
        if (px.isFinite() && py.isFinite()) {
            if (!initialized) {
                if (!relative) {
                    x=((px/w*2f-1f)*boundX).coerceIn(-boundX,boundX)
                    y=((1f-py/h*2f)*boundY).coerceIn(-boundY,boundY)
                    rawX=px; rawY=py; absoluteReady=true
                } else if (move) {
                    x=(px/h*1.7f).coerceIn(-boundX,boundX)
                    y=(-py/h*1.7f).coerceIn(-boundY,boundY)
                }
                initialized=true
            } else if (move) {
                var dx=0f; var dy=0f
                if (relative) { absoluteReady=false; dx=px; dy=py }
                else {
                    if (absoluteReady) { dx=px-rawX; dy=py-rawY }
                    rawX=px; rawY=py; absoluteReady=true
                }
                val tx=if(relative) dx/h*1.7f else dx/w*2f*boundX
                val ty=if(relative) -dy/h*1.7f else -dy/h*2f*boundY
                if (primaryDown && !release && !dragging) {
                    pendingX+=tx; pendingY+=ty
                    pendingPixelsX+=dx; pendingPixelsY+=dy
                    if (hypot(pendingPixelsX,pendingPixelsY)>=DRAG_SLOP_PX) {
                        dragging=true
                        rebase(x+pendingX,y+pendingY)
                        clearPending()
                    }
                } else if (!release) rebase(x+tx,y+ty)
            }
        }
        if (press || release) { dragging=false; clearPending() }
        buttons=next
        val dx=x-previousX; val dy=y-previousY
        return Edges(press,release,rising and 2 != 0,rising and 4 != 0,move && (dx!=0f || dy!=0f),dx,dy)
    }
    fun rebase(nx:Float,ny:Float) {
        if(nx.isFinite() && ny.isFinite()) { x=nx.coerceIn(-boundX,boundX); y=ny.coerceIn(-boundY,boundY) }
    }
    private fun clearPending() { pendingX=0f;pendingY=0f;pendingPixelsX=0f;pendingPixelsY=0f }
    fun releaseButtons() { buttons=0; dragging=false; clearPending() }
    fun resetMotionOrigin() { absoluteReady=false; clearPending() }
    fun clear() { active=false; initialized=false; absoluteReady=false; releaseButtons(); x=0f;y=0f }
    companion object { const val DRAG_SLOP_PX=5f }
}
