package com.dannylombardo.gpstracker.tracking

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.dannylombardo.gpstracker.data.TripRepository
import com.dannylombardo.gpstracker.garage.GarageRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Runs [TripRepository.trimIdleTails] once, so drives saved before the idle time at
 * the end was cut off get the same treatment as new ones. Drives that changed are
 * re-scored in the garage, since their time and distance moved.
 */
object IdleTailFix {
    private const val FILE = "one_time_fixes"
    private const val KEY_DONE = "idle_tail_trimmed_v1"
    private const val TAG = "IdleTailFix"

    fun runOnce(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DONE, false)) return
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val changed = TripRepository.get(app).trimIdleTails()
                prefs.edit { putBoolean(KEY_DONE, true) }
                Log.i(TAG, "Trimmed the idle end off ${changed.size} drives")
                if (changed.isNotEmpty()) GarageRepository.get(app).reanalyse(changed)
            } catch (e: Exception) {
                // Leaves the flag unset, so it's tried again next launch.
                Log.w(TAG, "Couldn't trim old drives", e)
            }
        }
    }
}
