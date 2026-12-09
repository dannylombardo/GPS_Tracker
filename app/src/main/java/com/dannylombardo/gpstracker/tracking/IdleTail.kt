package com.dannylombardo.gpstracker.tracking

import com.dannylombardo.gpstracker.tracking.TripDistanceTracker.Companion.distanceBetween

/**
 * Where a drive really ended, once the time after it is cut off.
 * [keepCount] is how many route points are part of the drive, [endTimeMillis] is the
 * time of the last of them, and [tailMeters] is the distance the cut-off points added.
 */
data class DriveEnd(val keepCount: Int, val endTimeMillis: Long, val tailMeters: Double) {
    fun trims(routeSize: Int) = keepCount < routeSize
}

/**
 * Finds the end of the actual driving in a recorded route. A drive is only closed a
 * few minutes after we leave the car (or after 10 minutes of not moving), so the
 * recording can carry on through parking, sitting still, and walking away from the
 * car. None of that is driving, so the drive should end where the car last moved.
 *
 * It works on the finished drive, looking back from the end. The car "last moved" at
 * the last point going at car speed ([drivingSpeed], faster than anyone walks or
 * jogs) held over two points in a row, plus any points straight after it that are still faster
 * than walking ([rollingSpeed]), so slowing down into the parking spot is kept.
 * A point's speed is the speed GPS reported, or if there was none, the distance from
 * the previous point minus both points' accuracy, over the time between them, so GPS
 * wander while parked can't pass for driving.
 */
object IdleTail {

    const val DRIVING_SPEED_MPS = 4.0 // ~14 km/h
    const val ROLLING_SPEED_MPS = 2.5 // ~9 km/h

    fun find(
        route: List<Fix>,
        drivingSpeed: Double = DRIVING_SPEED_MPS,
        rollingSpeed: Double = ROLLING_SPEED_MPS,
    ): DriveEnd {
        val whole = DriveEnd(route.size, route.lastOrNull()?.timeMillis ?: 0L, 0.0)
        if (route.size < 2) return whole

        val speeds = route.indices.map { speedAt(route, it) }
        fun fast(i: Int) = i in speeds.indices && (speeds[i] ?: 0.0) >= drivingSpeed
        // Car speed held over two points in a row: a single fast reading while walking
        // is a GPS spike, not driving.
        val lastDriving = route.indices.indexOfLast { fast(it) && (fast(it - 1) || fast(it + 1)) }
        // Never saw car speed at all: leave it alone rather than guess.
        if (lastDriving < 0) return whole

        var last = lastDriving
        while (last + 1 < route.size && (speeds[last + 1] ?: 0.0) >= rollingSpeed) last++
        if (last == route.size - 1) return whole

        var tail = 0.0
        for (i in last + 1 until route.size) tail += distanceBetween(route[i - 1], route[i])
        return DriveEnd(last + 1, route[last].timeMillis, tail)
    }

    private fun speedAt(route: List<Fix>, i: Int): Double? {
        route[i].speedMetersPerSecond?.let { return it.toDouble() }
        if (i == 0) return null
        val a = route[i - 1]
        val b = route[i]
        val seconds = (b.timeMillis - a.timeMillis) / 1000.0
        if (seconds <= 0) return null
        val noise = (a.accuracyMeters ?: 0f) + (b.accuracyMeters ?: 0f)
        return ((distanceBetween(a, b) - noise).coerceAtLeast(0.0)) / seconds
    }
}
