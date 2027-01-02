package com.dannylombardo.gpstracker.tracking

import android.content.Context
import androidx.core.content.edit

/** The user's tracking switches (automatic drive detection, gas station spotting) and car choices. */
object TrackingPrefs {
    private const val FILE = "tracking"
    private const val KEY_AUTO_TRACK = "auto_track"
    private const val KEY_SPOT_STATIONS = "spot_gas_stations"
    private const val KEY_ACTIVE_CAR = "active_car"
    private const val KEY_VIEWED_CAR = "viewed_car"
    private const val KEY_FALSE_START_AT = "false_start_at"
    private const val KEY_CAR_BLUETOOTH = "car_bluetooth"
    private const val KEY_CAR_BT_CONNECTED = "car_bt_connected_at"
    private const val KEY_HEARTBEAT_TRIP = "heartbeat_trip"
    private const val KEY_HEARTBEAT_AT = "heartbeat_at"
    private const val MAX_CONNECTED_MS = 8 * 60 * 60_000L

    fun isAutoTrackEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_TRACK, false)

    fun setAutoTrackEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putBoolean(KEY_AUTO_TRACK, enabled) }
    }

    /** On unless turned off: checks OpenStreetMap after each drive for a gas station stop. */
    fun isStationSpottingEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_SPOT_STATIONS, true)

    fun setStationSpottingEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putBoolean(KEY_SPOT_STATIONS, enabled) }
    }

    /** On unless turned off: the car's Bluetooth connecting starts a GPS check for a drive. */
    fun isCarBluetoothEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_CAR_BLUETOOTH, true)

    fun setCarBluetoothEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putBoolean(KEY_CAR_BLUETOOTH, enabled) }
    }

    /** The car new drives go to, or null if none was picked yet. */
    fun activeCarId(context: Context): Long? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getLong(KEY_ACTIVE_CAR, -1).takeIf { it >= 0 }

    fun setActiveCarId(context: Context, carId: Long) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putLong(KEY_ACTIVE_CAR, carId) }
    }

    /** The car the screens are showing, or null for all cars together. */
    fun viewedCarId(context: Context): Long? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getLong(KEY_VIEWED_CAR, -1).takeIf { it >= 0 }

    fun setViewedCarId(context: Context, carId: Long?) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putLong(KEY_VIEWED_CAR, carId ?: -1) }
    }

    /** Remembers when GPS last checked a possible drive and found we weren't driving. */
    fun setFalseStartAt(context: Context, timeMillis: Long) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putLong(KEY_FALSE_START_AT, timeMillis) }
    }

    fun falseStartAt(context: Context): Long =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getLong(KEY_FALSE_START_AT, 0)

    /**
     * Whether a car Bluetooth that counts (a picked one, or any car stereo if none are picked)
     * is connected right now. While it is, we're in the car with it running, so the motion
     * sensors' "left the vehicle" guesses (common while stopped in traffic) are ignored.
     */
    fun isCarBluetoothConnected(context: Context): Boolean =
        isCarBluetoothEnabled(context) &&
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getLong(KEY_CAR_BT_CONNECTED, 0).let { at ->
                // A missed disconnect mustn't stick forever.
                at > 0 && System.currentTimeMillis() - at < MAX_CONNECTED_MS
            }

    fun setCarBluetoothConnected(context: Context, connected: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit {
            putLong(KEY_CAR_BT_CONNECTED, if (connected) System.currentTimeMillis() else 0)
        }
    }

    /**
     * The drive being recorded and when the tracking service last checked in. Lets a drive
     * be picked back up after Android kills the app mid-drive even if the car sat still
     * (so no new GPS point was saved) for a while before that.
     */
    fun setHeartbeat(context: Context, tripId: Long?, timeMillis: Long) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit {
            putLong(KEY_HEARTBEAT_TRIP, tripId ?: -1)
            putLong(KEY_HEARTBEAT_AT, timeMillis)
        }
    }

    /** When the service last checked in while recording [tripId], or 0. */
    fun heartbeatFor(context: Context, tripId: Long): Long {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return if (prefs.getLong(KEY_HEARTBEAT_TRIP, -1) == tripId) prefs.getLong(KEY_HEARTBEAT_AT, 0) else 0
    }
}
