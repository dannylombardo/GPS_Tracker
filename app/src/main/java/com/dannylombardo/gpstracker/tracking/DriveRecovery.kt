package com.dannylombardo.gpstracker.tracking

import android.content.Context
import android.util.Log
import com.dannylombardo.gpstracker.data.TripRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Runs when the app's process starts. If Android killed the app in the middle of a drive,
 * the drive is picked back up rather than closed, and only drives abandoned long ago
 * (older than the tracking service's resume window) are tidied away.
 *
 * Before this, opening the app while the tracking service was briefly dead (killed by
 * the phone's battery saver, waiting to be restarted) closed the drive in progress, and
 * deleted it if it was still under 500 m: drives "cancelled themselves".
 */
object DriveRecovery {
    private const val TAG = "DriveRecovery"

    fun run(context: Context) {
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repository = TripRepository.get(app)
                val now = System.currentTimeMillis()
                val window = DriveTrackingService.RESUME_WINDOW_MS
                val heartbeat = { id: Long -> TrackingPrefs.heartbeatFor(app, id) }
                repository.closeStaleTrips(now, window, DriveTrackingService.MIN_TRIP_METERS, heartbeat)
                if (!DriveState.isServiceRunning && repository.findResumableTrip(now, window, heartbeat) != null) {
                    // The service resumes it (or ignores this if it's already recording).
                    DriveTrackingService.resume(app)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Couldn't check for an interrupted drive", e)
            }
        }
    }
}
