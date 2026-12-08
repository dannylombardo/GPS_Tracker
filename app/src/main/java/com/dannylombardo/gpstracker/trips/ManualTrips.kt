package com.dannylombardo.gpstracker.trips

import com.dannylombardo.gpstracker.data.Driver
import com.dannylombardo.gpstracker.data.Trip

/** Turns what was typed into the "Add trip" sheet into a drive, and back again for editing. */
object ManualTrips {

    /** Used for the trip's length in time when there's no route to go by. */
    const val FALLBACK_SPEED_KMH = 50.0

    /** The sheet's answers, before they become a [Trip]. */
    data class Form(
        val from: Place?,
        val to: Place?,
        val startTime: Long,
        val distanceMeters: Double,
        val route: PlannedRoute?,
        val roundTrip: Boolean,
        val driver: Driver,
        val carId: Long?,
    )

    /**
     * The total distance for a route, there and back when [roundTrip].
     */
    fun routeDistance(route: PlannedRoute, roundTrip: Boolean): Double =
        route.distanceMeters * if (roundTrip) 2 else 1

    /**
     * How long the trip took, going by the route's average speed so an edited distance
     * still gives a sensible time, or [FALLBACK_SPEED_KMH] with no route.
     */
    fun durationMillis(distanceMeters: Double, route: PlannedRoute?): Long {
        val speed = route
            ?.takeIf { it.durationMillis > 0 && it.distanceMeters > 0 }
            ?.let { it.distanceMeters / (it.durationMillis / 1000.0) }
            ?: (FALLBACK_SPEED_KMH / 3.6)
        return Math.round(distanceMeters / speed * 1000).coerceAtLeast(60_000L)
    }

    /** The drive to save; [existing] keeps its id, car history and bin state when editing. */
    fun toTrip(form: Form, existing: Trip? = null): Trip {
        val base = existing ?: Trip(startTime = form.startTime)
        return base.withDriver(form.driver).copy(
            startTime = form.startTime,
            endTime = form.startTime + durationMillis(form.distanceMeters, form.route),
            distanceMeters = form.distanceMeters,
            topSpeedMetersPerSecond = null,
            carId = form.carId ?: base.carId,
            isManual = true,
            fromPlace = form.from?.name,
            toPlace = form.to?.name,
            plannedRoute = form.route?.geometry?.takeIf { it.isNotEmpty() },
            isRoundTrip = form.roundTrip,
        )
    }

    /** A saved trip's route, scaled to one way, so editing it keeps the same pace. */
    fun routeOf(trip: Trip): PlannedRoute? {
        val geometry = trip.plannedRoute ?: return null
        val legs = if (trip.isRoundTrip) 2 else 1
        val end = trip.endTime ?: return null
        return PlannedRoute(trip.distanceMeters / legs, (end - trip.startTime) / legs, geometry)
    }

    /** The places a saved trip went between, rebuilt from its route's ends for editing. */
    fun endpoints(trip: Trip): Pair<Place?, Place?> {
        val line = trip.plannedRoute?.let(Polyline::decode).orEmpty()
        fun place(name: String?, index: Int) = name?.let { n ->
            line.getOrNull(index)?.let { Place(n, null, it.latitude, it.longitude) }
        }
        return place(trip.fromPlace, 0) to place(trip.toPlace, line.lastIndex)
    }
}
