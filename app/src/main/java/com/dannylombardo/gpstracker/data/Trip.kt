package com.dannylombardo.gpstracker.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One drive. [endTime] stays null while the drive is still being recorded.
 * [isMine] is the answer to "who was driving?": null until answered. Unanswered
 * drives count as yours, so ignoring the question never loses a drive.
 * [notMyCar] marks a drive that wasn't in any of your cars at all (a friend's car,
 * a rental): it stays listed but counts towards nothing, not your totals and not
 * any car's fuel economy or upkeep. [carId] is the car it was driven in. [deletedAt] is set while the drive sits in
 * Recently deleted: it's left out of everything until restored, or removed for good
 * once it has been there for [DriveBin.KEEP_DAYS] days.
 *
 * A trip typed in by hand (one the phone didn't record, say someone else had the car)
 * has [isManual] set, no route points, the place names it went between, and the road
 * route worked out for it as an encoded polyline in [plannedRoute]. Its times are an
 * estimate and it has no top speed.
 */
@Entity(tableName = "trips")
data class Trip(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startTime: Long,
    val endTime: Long? = null,
    val distanceMeters: Double = 0.0,
    val topSpeedMetersPerSecond: Double? = null,
    val isMine: Boolean? = null,
    val carId: Long? = null,
    val deletedAt: Long? = null,
    @ColumnInfo(defaultValue = "0") val isManual: Boolean = false,
    val fromPlace: String? = null,
    val toPlace: String? = null,
    val plannedRoute: String? = null,
    @ColumnInfo(defaultValue = "0") val isRoundTrip: Boolean = false,
    @ColumnInfo(defaultValue = "0") val notMyCar: Boolean = false,
) {
    /** Counts towards your own totals: you drove (or haven't said), in one of your cars. */
    val countsAsMine: Boolean get() = isMine != false && !notMyCar

    /** Counts towards its car's fuel economy and upkeep, whoever drove. */
    val countsForCar: Boolean get() = !notMyCar

    /** The answer to "who was driving?", or null while it's unanswered. */
    val driver: Driver?
        get() = when {
            notMyCar -> Driver.NOT_MY_CAR
            isMine == true -> Driver.ME
            isMine == false -> Driver.SOMEONE_ELSE
            else -> null
        }

    fun withDriver(driver: Driver): Trip =
        copy(isMine = driver == Driver.ME, notMyCar = driver == Driver.NOT_MY_CAR)

    /** Distance over the whole time from start to end, stops included. */
    val averageSpeedMetersPerSecond: Double?
        get() {
            val seconds = ((endTime ?: return null) - startTime) / 1000.0
            return if (seconds > 0) distanceMeters / seconds else null
        }
}

/**
 * Who drove: you, someone else in your car (counts for the car's fuel economy, not
 * your totals), or a drive not in your car at all (counts towards nothing).
 */
enum class Driver(val label: String) {
    ME("Me"),
    SOMEONE_ELSE("Someone else"),
    NOT_MY_CAR("Not my car"),
}

/** A GPS fix recorded during a trip; together these make up the route. */
@Entity(
    tableName = "route_points",
    foreignKeys = [
        ForeignKey(
            entity = Trip::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("tripId")],
)
data class RoutePoint(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long,
    val time: Long,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float?,
    val speedMetersPerSecond: Float?,
)
