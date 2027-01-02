package dev.kurucan.vision

/** Resolution steps only; does not change refresh rate or app display sizes. */
class RenderPolicy {
    private val levels = floatArrayOf(0.85f,1.0f,1.2f,1.4f)
    private val s24Levels = floatArrayOf(0.70f,0.85f,1.0f,1.15f)
    private var tuned = false
    private var index = 2
    private var bad = 0
    private var good = 0
    private var memoryPressure=false
    fun memory(low:Boolean){if(memoryPressure!=low){memoryPressure=low;good=0;bad=0}}
    val scale get() = (if (tuned) s24Levels else levels)[index]
    fun tune(s24: Boolean) {
        if (tuned == s24) return
        tuned = s24; index = 2; bad = 0; good = 0
    }
    private fun cap(mode: Int, heat: Int): Int =
        minOf(if (mode == 2) 1 else if (tuned && mode == 0) 2 else 3, when { heat >= 2 -> 0; heat == 1 -> 1; else -> 3 },if(memoryPressure)0 else 3)
    fun constrain(mode: Int, heat: Int) { val next=index.coerceAtMost(cap(mode, heat));if(next!=index){index=next;good=0;bad=0} }
    fun sample(fps: Int, worstMs: Int, mode: Int, heat: Int) {
        constrain(mode, heat)
        val ceiling = cap(mode, heat)
        if(index>=ceiling){good=0}
        if (fps < 52 || worstMs > 55) { bad++; good = 0 }
        else if (fps >= 58 && worstMs <= 27) { if(index<ceiling)good++; bad = 0 }
        else { good = 0; bad = 0 }
        if (bad >= (if (tuned && fps < 45) 1 else 2)) { index = (index - 1).coerceAtLeast(0); bad = 0 }
        else if (good >= (if (mode == 1) 3 else if (tuned) 8 else 5)) { index = (index + 1).coerceAtMost(ceiling); good = 0 }
    }
}
