package com.dannylombardo.gpstracker.tracking

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.dannylombardo.gpstracker.GpsTrackerApp
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.data.Driver
import com.dannylombardo.gpstracker.data.TripRepository
import com.dannylombardo.gpstracker.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * After each drive, asks "were you driving?" so drives where someone else drove
 * (or you were a passenger) can be left out of your totals.
 */
object DriverCheck {
    internal const val ACTION_ANSWER = "com.dannylombardo.gpstracker.action.DRIVER_ANSWER"
    internal const val EXTRA_TRIP_ID = "tripId"
    internal const val EXTRA_DRIVER = "driver"

    // Leaves room below for the tracking notification's id.
    private const val NOTIFICATION_ID_BASE = 1_000

    private fun notificationId(tripId: Long) = NOTIFICATION_ID_BASE + (tripId % 1_000_000).toInt()

    @SuppressLint("MissingPermission")
    fun ask(context: Context, tripId: Long, distanceMeters: Double) {
        if (!Permissions.hasNotifications(context)) return
        val openDrive = PendingIntent.getActivity(
            context,
            notificationId(tripId),
            MainActivity.openTripIntent(context, tripId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, GpsTrackerApp.CHANNEL_DRIVER_CHECK)
            .setSmallIcon(R.drawable.ic_car)
            .setContentTitle("Were you driving?")
            .setContentText(
                String.format(Locale.getDefault(), "Drive of %.1f km just ended", distanceMeters / 1000),
            )
            .setContentIntent(openDrive)
            .addAction(0, Driver.ME.label, answerIntent(context, tripId, Driver.ME))
            .addAction(0, Driver.SOMEONE_ELSE.label, answerIntent(context, tripId, Driver.SOMEONE_ELSE))
            .addAction(0, Driver.NOT_MY_CAR.label, answerIntent(context, tripId, Driver.NOT_MY_CAR))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(notificationId(tripId), notification)
    }

    fun dismiss(context: Context, tripId: Long) {
        NotificationManagerCompat.from(context).cancel(notificationId(tripId))
    }

    private fun answerIntent(context: Context, tripId: Long, driver: Driver): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            // Unique per trip and answer, so the buttons don't overwrite each other's extras.
            notificationId(tripId) * 3 + driver.ordinal,
            Intent(context, DriverAnswerReceiver::class.java)
                .setAction(ACTION_ANSWER)
                .putExtra(EXTRA_TRIP_ID, tripId)
                .putExtra(EXTRA_DRIVER, driver.name),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}

/** Saves the answer from a notification button. */
class DriverAnswerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DriverCheck.ACTION_ANSWER) return
        val tripId = intent.getLongExtra(DriverCheck.EXTRA_TRIP_ID, -1)
        if (tripId < 0) return
        val driver = intent.getStringExtra(DriverCheck.EXTRA_DRIVER)
            ?.let { name -> Driver.entries.firstOrNull { it.name == name } } ?: Driver.ME
        DriverCheck.dismiss(context, tripId)

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                TripRepository.get(context.applicationContext).setDriver(tripId, driver)
            } finally {
                pending.finish()
            }
        }
    }
}
