package com.careloop.app

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import androidx.compose.runtime.mutableStateListOf

/** Measured speed of each on-device step. Holds numbers only, never what was said or read, and forgets them when the app closes. */
object Perf {
    enum class Stage(val title: String) { SPEECH("Speech to text"), RULES("Rules draft"), LLM("AI draft"), CAMERA("Strip reading") }

    /** [ms] is the whole step as the user waits for it. [detail] holds the figures behind it. */
    data class Run(val stage: Stage, val ms: Double, val detail: String)

    val runs = mutableStateListOf<Run>()
    private val main = Handler(Looper.getMainLooper())

    fun add(stage: Stage, startNanos: Long, detail: String = "") {
        val ms = (System.nanoTime() - startNanos) / 1e6
        main.post { runs.add(0, Run(stage, ms, detail)); if (runs.size > 400) runs.removeAt(runs.lastIndex) }
    }

    fun of(stage: Stage) = runs.filter { it.stage == stage }

    fun percentile(values: List<Double>, p: Double) = values.sorted().let { it[((it.size - 1) * p).toInt()] }

    fun time(ms: Double) = when { ms < 10 -> "%.1f ms".format(ms); ms < 1000 -> "%.0f ms".format(ms); else -> "%.1f s".format(ms / 1000) }

    data class Phone(val name: String, val chip: String, val memoryMb: Long, val heat: String, val batteryC: Float?)

    fun phone(context: Context): Phone {
        val heat = if (Build.VERSION.SDK_INT < 29) "Not reported" else when (context.getSystemService(PowerManager::class.java).currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "Normal"
            PowerManager.THERMAL_STATUS_LIGHT -> "Warm"
            PowerManager.THERMAL_STATUS_MODERATE -> "Hot, slowing a little"
            else -> "Very hot, slowing down"
        }
        val temp = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)?.takeIf { it > 0 }
        return Phone("${Build.MANUFACTURER} ${Build.MODEL}", if (Build.VERSION.SDK_INT >= 31) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else Build.HARDWARE, Debug.getPss() / 1024, heat, temp?.div(10f))
    }
}
