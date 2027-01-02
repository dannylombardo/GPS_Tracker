package com.dannylombardo.gpstracker

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.dannylombardo.gpstracker.tracking.DriveRecovery
import com.dannylombardo.gpstracker.tracking.IdleTailFix

class GpsTrackerApp : Application() {

    override fun onCreate() {
        super.onCreate()
        val tracking = NotificationChannel(
            CHANNEL_TRACKING,
            getString(R.string.channel_tracking_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply { description = getString(R.string.channel_tracking_description) }
        val driverCheck = NotificationChannel(
            CHANNEL_DRIVER_CHECK,
            getString(R.string.channel_driver_check_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = getString(R.string.channel_driver_check_description) }
        val fuel = NotificationChannel(
            CHANNEL_FUEL,
            getString(R.string.channel_fuel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = getString(R.string.channel_fuel_description) }
        getSystemService(NotificationManager::class.java)
            .createNotificationChannels(listOf(tracking, driverCheck, fuel))
        // Older drives still include the idle time after the car stopped; cut it off once.
        IdleTailFix.runOnce(this)
        // Pick up a drive Android interrupted, and tidy away ones abandoned long ago.
        DriveRecovery.run(this)
    }

    companion object {
        const val CHANNEL_TRACKING = "drive_tracking"
        const val CHANNEL_DRIVER_CHECK = "driver_check"
        const val CHANNEL_FUEL = "fuel_up"
    }
}
