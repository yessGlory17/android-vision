package dev.kurucan.vision

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager

/** As the phone heats up, first reduces load, then closes VR on its own at dangerous levels. */
class ThermalGuard(private val context: Context, private val onChange: (Level) -> Unit) {
    enum class Level { COOL, WARM, HOT, CRITICAL }

    private val power = context.getSystemService(PowerManager::class.java)
    private var status = PowerManager.THERMAL_STATUS_NONE

    @Volatile var batteryTemp = 0f; private set
    @Volatile var batteryPercent = -1; private set
    @Volatile var level = Level.COOL; private set
    val temperatureLabel: String get() = if (batteryTemp > 0f) String.format(java.util.Locale.US, "%.1f°C", batteryTemp) else "--°C"

    private val listener = PowerManager.OnThermalStatusChangedListener { status = it; evaluate() }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent) = readBattery(i)
    }

    fun start() {
        power.addThermalStatusListener(context.mainExecutor, listener)
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let(::readBattery)
    }

    fun stop() {
        power.removeThermalStatusListener(listener)
        context.unregisterReceiver(receiver)
    }

    private fun readBattery(i: Intent) {
        batteryTemp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        batteryPercent = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        evaluate()
    }

    private fun evaluate() {
        val next = classify(status, batteryTemp, level)
        if (next != level) {
            level = next
            onChange(next)
        }
    }

    companion object {
        /** [current] is for hysteresis: a level doesn't drop until 1.5 degrees below its threshold. */
        fun classify(status: Int, temp: Float, current: Level): Level {
            fun over(limit: Float, l: Level) = temp >= if (current >= l) limit - 1.5f else limit
            return when {
                status >= PowerManager.THERMAL_STATUS_CRITICAL || over(47f, Level.CRITICAL) -> Level.CRITICAL
                status >= PowerManager.THERMAL_STATUS_SEVERE || over(43f, Level.HOT) -> Level.HOT
                status >= PowerManager.THERMAL_STATUS_MODERATE || over(39f, Level.WARM) -> Level.WARM
                else -> Level.COOL
            }
        }
    }
}
