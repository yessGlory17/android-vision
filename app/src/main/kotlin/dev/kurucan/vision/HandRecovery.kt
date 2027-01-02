package dev.kurucan.vision

/** GL-thread policy. Recovery is latched: a returning hand cannot steal the gaze cursor. */
class HandRecovery {
    var active = false; private set
    var fullGaze = false; private set
    var retryPending = false; private set
    private var missingSince = -1L
    private var openSince = -1L
    private var retryUntil = 0L
    private var simulatedUntil = 0L
    fun simulated(now: Long) = now < simulatedUntil
    fun simulate(now: Long) {
        simulatedUntil = now + 15000L
        active = true; fullGaze = false; retryPending = false
        openSince = -1L
    }
    fun enableGaze() { active = true; fullGaze = true; retryPending = false; openSince = -1L }
    fun retry(now: Long) {
        simulatedUntil = 0L
        active = true; retryPending = true; retryUntil = now + 12000L; openSince = -1L
    }
    fun tick(now: Long, stereo: Boolean, mouse: Boolean, handEnabled: Boolean, fresh: Boolean, open: Boolean) {
        if (!stereo) { active = false; fullGaze = false; retryPending = false; missingSince = -1L; openSince = -1L; simulatedUntil = 0; return }
        if (mouse) { openSince = -1L; return }
        val usable = handEnabled && fresh && !simulated(now)
        if (!active) {
            if (usable) missingSince = -1L
            else {
                if (missingSince < 0L) missingSince = now
                if (now - missingSince >= 1500L) { active = true; fullGaze = false }
            }
        }
        if (active && retryPending) {
            if (now >= retryUntil) { retryPending = false; openSince = -1L; return }
            if (usable && open) {
                if (openSince < 0L) openSince = now
                if (now - openSince >= 550L) {
                    active = false; fullGaze = false; retryPending = false
                    missingSince = -1L; openSince = -1L
                }
            } else openSince = -1L
        }
    }
}
