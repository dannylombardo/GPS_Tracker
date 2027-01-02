package com.dannylombardo.gpstracker.data

import android.content.Context
import com.dannylombardo.gpstracker.tracking.Fix
import com.dannylombardo.gpstracker.tracking.IdleTail
import com.dannylombardo.gpstracker.tracking.TripDistanceTracker
import kotlinx.coroutines.flow.Flow

class TripRepository(private val dao: TripDao) {

    fun observeFinishedTrips(): Flow<List<Trip>> = dao.observeFinishedTrips()

    fun observeTrip(tripId: Long): Flow<Trip?> = dao.observeTrip(tripId)

    suspend fun startTrip(startTime: Long, carId: Long): Long =
        dao.insertTrip(Trip(startTime = startTime, carId = carId))

    /** Saves a trip typed in by hand, new or edited. Returns its id. */
    suspend fun saveManualTrip(trip: Trip): Long =
        if (trip.id == 0L) dao.insertTrip(trip) else trip.id.also { dao.updateTrip(trip) }

    suspend fun trip(tripId: Long): Trip? = dao.trip(tripId)

    suspend fun addPoint(point: RoutePoint, distanceMeters: Double, topSpeedMetersPerSecond: Double) {
        dao.insertPoint(point)
        dao.updateProgress(point.tripId, distanceMeters, topSpeedMetersPerSecond)
    }

    suspend fun setDriver(tripId: Long, driver: Driver) =
        dao.setDriver(tripId, isMine = driver == Driver.ME, notMyCar = driver == Driver.NOT_MY_CAR)

    suspend fun setCar(tripId: Long, carId: Long) = dao.setCar(tripId, carId)

    fun observeBinnedTrips(): Flow<List<Trip>> = dao.observeBinnedTrips()

    /** Moves a drive to Recently deleted, out of every list and total. */
    suspend fun moveToBin(tripId: Long, now: Long) = dao.setDeletedAt(tripId, now)

    suspend fun restore(tripId: Long) = dao.setDeletedAt(tripId, null)

    /** Removes a drive and its route for good. */
    suspend fun deleteTrip(tripId: Long) = dao.deleteTrip(tripId)

    suspend fun emptyBin() = dao.emptyBin()

    /** Clears out drives that have sat in Recently deleted longer than [DriveBin.KEEP_DAYS]. */
    suspend fun purgeExpired(now: Long) = dao.deleteBinnedBefore(DriveBin.expiryCutoff(now))

    suspend fun lastPoint(tripId: Long): RoutePoint? = dao.lastPoint(tripId)

    suspend fun routePoints(tripId: Long): List<RoutePoint> = dao.routePoints(tripId)

    /**
     * Closes a trip. Trips shorter than [minDistanceMeters] are false starts
     * (sitting in a parked car, a bus that barely moved) and get deleted.
     * Returns true if the trip was kept.
     */
    suspend fun finishTrip(
        tripId: Long,
        endTime: Long,
        distanceMeters: Double,
        topSpeedMetersPerSecond: Double?,
        minDistanceMeters: Double,
    ): Boolean {
        if (distanceMeters < minDistanceMeters) {
            dao.deleteTrip(tripId)
            return false
        }
        dao.finishTrip(tripId, endTime, distanceMeters, topSpeedMetersPerSecond)
        return true
    }

    /**
     * An unfinished trip whose last fix is newer than [windowMillis] can be picked
     * back up, e.g. when Android restarted the tracking service mid-drive.
     */
    suspend fun findResumableTrip(now: Long, windowMillis: Long, heartbeat: (Long) -> Long = { 0L }): Trip? =
        dao.unfinishedTrips().firstOrNull { trip ->
            // The tracking service checks in even while the car sits still, when no points are saved.
            val lastSeen = maxOf(dao.lastPoint(trip.id)?.time ?: trip.startTime, heartbeat(trip.id))
            now - lastSeen <= windowMillis
        }

    /**
     * Closes open trips nobody has touched for [windowMillis] (a killed app that never came
     * back), leaving any that could still be resumed, including one that's just starting.
     */
    suspend fun closeStaleTrips(now: Long, windowMillis: Long, minDistanceMeters: Double, heartbeat: (Long) -> Long) {
        dao.unfinishedTrips()
            .filter { trip ->
                val lastSeen = maxOf(dao.lastPoint(trip.id)?.time ?: trip.startTime, heartbeat(trip.id))
                now - lastSeen > windowMillis
            }
            .forEach { trip ->
                finishRecordedTrip(trip.id, trip.distanceMeters, trip.topSpeedMetersPerSecond, minDistanceMeters, trip.startTime)
            }
    }

    /** Closes trips left open by a crash or a killed process, ending them where the car last moved. */
    suspend fun closeAbandonedTrips(exceptTripId: Long?, minDistanceMeters: Double) {
        dao.unfinishedTrips()
            .filter { it.id != exceptTripId }
            .forEach { trip ->
                finishRecordedTrip(trip.id, trip.distanceMeters, trip.topSpeedMetersPerSecond, minDistanceMeters, trip.startTime)
            }
    }

    /**
     * Closes a drive the phone recorded, cutting off any time at the end that wasn't
     * driving (parked, walking away from the car), see [IdleTail]. Those points stay
     * saved but fall after the end time, so they're no longer part of the drive's
     * route, time or distance. Returns whether the drive was kept, and its route.
     */
    suspend fun finishRecordedTrip(
        tripId: Long,
        distanceMeters: Double,
        topSpeedMetersPerSecond: Double?,
        minDistanceMeters: Double,
        fallbackEndTime: Long,
        endAtMillis: Long? = null,
    ): Pair<Boolean, List<Fix>> {
        val route = dao.allRoutePoints(tripId).map { it.toFix() }
        if (endAtMillis != null) {
            // A known end point (the car's Bluetooth dropping, checked against GPS): the
            // drive ends right there, and anything recorded after it (walking away) is cut.
            val kept = route.filter { it.timeMillis <= endAtMillis }
            val after = route.drop((kept.size - 1).coerceAtLeast(0)).takeIf { kept.isNotEmpty() } ?: route
            val tailMeters = after.zipWithNext { a, b -> TripDistanceTracker.distanceBetween(a, b) }.sum()
            val distance = (distanceMeters - tailMeters).coerceAtLeast(0.0)
            return finishTrip(tripId, endAtMillis, distance, topSpeedMetersPerSecond, minDistanceMeters) to kept
        }
        val end = IdleTail.find(route)
        val kept = route.take(end.keepCount)
        val endTime = kept.lastOrNull()?.timeMillis ?: fallbackEndTime
        val distance = (distanceMeters - end.tailMeters).coerceAtLeast(0.0)
        return finishTrip(tripId, endTime, distance, topSpeedMetersPerSecond, minDistanceMeters) to kept
    }

    /**
     * One-time fix for drives saved before the idle tail was cut off: moves each one's
     * end back to where the car last moved. Nothing is deleted, and a drive that's
     * already right is left alone, so running it again changes nothing.
     * Returns the ids of the drives that changed.
     */
    suspend fun trimIdleTails(): List<Long> =
        dao.recordedFinishedTrips().mapNotNull { trip ->
            val route = dao.routePoints(trip.id).map { it.toFix() }
            val end = IdleTail.find(route)
            if (!end.trims(route.size)) return@mapNotNull null
            dao.setEnd(trip.id, end.endTimeMillis, (trip.distanceMeters - end.tailMeters).coerceAtLeast(0.0))
            trip.id
        }

    companion object {
        fun get(context: Context) = TripRepository(AppDatabase.get(context).tripDao())
    }
}

fun RoutePoint.toFix() = Fix(latitude, longitude, time, accuracyMeters, speedMetersPerSecond)
