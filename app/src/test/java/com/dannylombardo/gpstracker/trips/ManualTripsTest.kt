package com.dannylombardo.gpstracker.trips

import com.dannylombardo.gpstracker.data.Driver
import com.dannylombardo.gpstracker.data.Trip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualTripsTest {

    private val home = Place("Home", "Ottawa", 45.0, -75.0)
    private val costco = Place("Costco", "Kanata", 45.3, -75.9)
    private val route = PlannedRoute(distanceMeters = 20_000.0, durationMillis = 20 * 60_000L, geometry = "_p~iF~ps|U_ulLnnqC")

    private fun form(distance: Double = 20_000.0, roundTrip: Boolean = false, route: PlannedRoute? = this.route) =
        ManualTrips.Form(home, costco, startTime = 1_000_000L, distanceMeters = distance, route = route, roundTrip = roundTrip, driver = Driver.SOMEONE_ELSE, carId = 2)

    @Test
    fun buildsATripAtTheRoutesPace() {
        val trip = ManualTrips.toTrip(form())
        assertTrue(trip.isManual)
        assertEquals(0L, trip.id)
        assertEquals(20_000.0, trip.distanceMeters, 0.0)
        assertEquals(1_000_000L + 20 * 60_000L, trip.endTime)
        assertEquals(false, trip.isMine)
        assertFalse(trip.countsAsMine)
        assertEquals(2L, trip.carId)
        assertEquals("Home", trip.fromPlace)
        assertEquals("Costco", trip.toPlace)
        assertNull(trip.topSpeedMetersPerSecond)
        assertEquals(route.geometry, trip.plannedRoute)
    }

    @Test
    fun editedDistanceKeepsThePace() {
        // 30 km at the route's 60 km/h takes 30 minutes.
        assertEquals(30 * 60_000L, ManualTrips.durationMillis(30_000.0, route))
        // With no route, 50 km/h.
        assertEquals(36 * 60_000L, ManualTrips.durationMillis(30_000.0, null))
        // Never under a minute.
        assertEquals(60_000L, ManualTrips.durationMillis(10.0, route))
    }

    @Test
    fun roundTripDoublesTheRoute() {
        assertEquals(40_000.0, ManualTrips.routeDistance(route, roundTrip = true), 0.0)
        assertEquals(20_000.0, ManualTrips.routeDistance(route, roundTrip = false), 0.0)
    }

    @Test
    fun editingKeepsIdAndBinStateAndRebuildsEnds() {
        val saved = ManualTrips.toTrip(form(distance = 40_000.0, roundTrip = true)).copy(id = 7)
        val edited = ManualTrips.toTrip(form(distance = 25_000.0), existing = saved)
        assertEquals(7L, edited.id)
        assertEquals(25_000.0, edited.distanceMeters, 0.0)
        assertFalse(edited.isRoundTrip)

        val (from, to) = ManualTrips.endpoints(saved)
        assertEquals("Home", from!!.name)
        assertEquals(38.5, from.latitude, 1e-9)
        assertEquals("Costco", to!!.name)
        assertEquals(40.7, to.latitude, 1e-9)

        // The route comes back one way, at the same pace.
        val back = ManualTrips.routeOf(saved)!!
        assertEquals(20_000.0, back.distanceMeters, 1e-6)
        assertEquals(20 * 60_000L, back.durationMillis)
    }

    @Test
    fun aTripWithoutPlacesStillSaves() {
        val trip = ManualTrips.toTrip(ManualTrips.Form(null, null, 0L, 5_000.0, null, false, Driver.ME, null), existing = Trip(id = 3, startTime = 0, carId = 1))
        assertEquals(1L, trip.carId)
        assertNull(trip.plannedRoute)
        assertEquals(Pair(null, null), ManualTrips.endpoints(trip))
        assertNull(ManualTrips.routeOf(trip))
    }

    @Test
    fun notMyCarCountsTowardsNothing() {
        val trip = ManualTrips.toTrip(form().copy(driver = Driver.NOT_MY_CAR))
        assertEquals(Driver.NOT_MY_CAR, trip.driver)
        assertFalse(trip.countsAsMine)
        assertFalse(trip.countsForCar)
        // Switching back to a driver in your car clears it.
        val mine = trip.withDriver(Driver.ME)
        assertTrue(mine.countsAsMine && mine.countsForCar)
        assertEquals(Driver.ME, mine.driver)
    }
}
