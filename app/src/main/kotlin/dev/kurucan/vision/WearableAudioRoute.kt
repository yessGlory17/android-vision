package dev.kurucan.vision

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler

/** Requests a communication route, not proof of the recognition provider's actual mic. */
class WearableAudioRoute(context: Context, private val main: Handler, private val lost: () -> Unit) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private var selected: Int? = null
    private var acquiredMode = false
    private var requested = false
    private var wasConfirmed = false
    private var registered = false
    private val listener = AudioManager.OnCommunicationDeviceChangedListener { device ->
        if (requested && selected == device?.id) wasConfirmed = true
        else if (requested && wasConfirmed) lost()
    }

    fun request(): Boolean = runCatching {
        if (audio.mode != AudioManager.MODE_NORMAL) return false
        val device = audio.availableCommunicationDevices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLE_HEADSET || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        } ?: return false
        selected = device.id
        audio.addOnCommunicationDeviceChangedListener({ runnable -> main.post(runnable) }, listener)
        registered = true
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        acquiredMode = true
        requested = audio.setCommunicationDevice(device)
        requested
    }.getOrDefault(false)

    fun confirmed(): Boolean {
        val ok = requested && runCatching { audio.communicationDevice?.id == selected }.getOrDefault(false)
        if (ok) wasConfirmed = true
        return ok
    }

    fun close() {
        if (registered) runCatching { audio.removeOnCommunicationDeviceChangedListener(listener) }
        registered = false
        val clear = requested
        requested = false
        if (clear) runCatching { audio.clearCommunicationDevice() }
        if (acquiredMode) runCatching {
            if (audio.mode == AudioManager.MODE_IN_COMMUNICATION) audio.mode = AudioManager.MODE_NORMAL
        }
        acquiredMode = false
    }
}
