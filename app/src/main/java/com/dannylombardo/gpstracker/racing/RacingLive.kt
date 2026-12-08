package com.dannylombardo.gpstracker.racing

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class RacingMode { Drag, RollOn, Laps }

/** How good the satellite signal is right now. */
data class GpsStatus(
    val hasFix: Boolean = false,
    /** Fixes per second actually arriving. */
    val hz: Double = 0.0,
    val accuracy: Double? = null,
    val speedAccuracy: Double? = null,
    val satellitesUsed: Int = 0,
    val satellitesSeen: Int = 0,
) {
    /** 0 = no use, 1 = rough, 2 = good, 3 = excellent. */
    val grade: Int
        get() = when {
            !hasFix || (accuracy ?: 99.0) > DragSession.MAX_ACCURACY -> 0
            (accuracy ?: 99.0) <= 5 && (speedAccuracy ?: 0.3) <= 0.5 && hz >= 5 && satellitesUsed >= 10 -> 3
            (accuracy ?: 99.0) <= 10 && (speedAccuracy ?: 0.5) <= 1.0 && satellitesUsed >= 6 -> 2
            else -> 1
        }
}

data class DragLive(
    val phase: DragSession.Phase,
    val launchT: Double?,
    val running: RunResult?,
    val last: RunResult?,
    val runs: Int,
)

data class RollLive(val def: MetricDef, val armed: Boolean, val last: RunResult?, val runs: Int)

data class LapLive(
    val trackId: Long?,
    val trackName: String?,
    val lineSet: Boolean,
    val splits: Int,
    val lapStartT: Double?,
    val laps: List<Lap>,
    val bestTime: Double?,
    val delta: Double?,
    val currentSectors: List<Double>,
    val bestSectors: List<Double>,
    /** The last finished lap's number and whether it was a best, to flash on screen. */
    val flash: Pair<Int, Boolean>?,
)

/** Everything the racing screens show while a session is on. Null when it's off. */
data class RacingState(
    val mode: RacingMode,
    val gps: GpsStatus,
    /** m/s, from the latest fix. */
    val speed: Double?,
    /** Forward (+) or braking (−) g, from the accelerometer. */
    val g: Double,
    val peakG: Double,
    val drag: DragLive? = null,
    val roll: RollLive? = null,
    val lap: LapLive? = null,
)

object RacingLive {
    private val _state = MutableStateFlow<RacingState?>(null)
    val state: StateFlow<RacingState?> = _state.asStateFlow()

    internal fun set(state: RacingState?) {
        _state.value = state
    }
}

object RacingPrefs {
    private const val FILE = "racing"
    private const val KEY_ROLLOUT = "rollout"
    private const val KEY_MPH = "mph"
    private const val KEY_ROLL_ON = "roll_on"
    private const val KEY_SOUNDS = "sounds"

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun rollout(context: Context) = prefs(context).getBoolean(KEY_ROLLOUT, false)
    fun setRollout(context: Context, on: Boolean) = prefs(context).edit { putBoolean(KEY_ROLLOUT, on) }

    /** Show live speed in mph rather than km/h. */
    fun mph(context: Context) = prefs(context).getBoolean(KEY_MPH, false)
    fun setMph(context: Context, on: Boolean) = prefs(context).edit { putBoolean(KEY_MPH, on) }

    fun rollOn(context: Context): String = prefs(context).getString(KEY_ROLL_ON, null) ?: "80-120kmh"
    fun setRollOn(context: Context, id: String) = prefs(context).edit { putString(KEY_ROLL_ON, id) }

    fun sounds(context: Context) = prefs(context).getBoolean(KEY_SOUNDS, true)
    fun setSounds(context: Context, on: Boolean) = prefs(context).edit { putBoolean(KEY_SOUNDS, on) }
}
