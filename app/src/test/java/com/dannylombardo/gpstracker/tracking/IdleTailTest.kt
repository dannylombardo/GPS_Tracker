package com.dannylombardo.gpstracker.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IdleTailTest {

    private val metersPerDegreeLat = 111_195.0

    private fun at(northMeters: Double, seconds: Long, speed: Float? = null, accuracy: Float? = 5f) =
        Fix(
            latitude = 45.0 + northMeters / metersPerDegreeLat,
            longitude = -75.0,
            timeMillis = seconds * 1000,
            accuracyMeters = accuracy,
            speedMetersPerSecond = speed,
        )

    /** Driving north at 20 m/s with a fix every 5 s. */
    private fun driving(fromMeters: Double, fromSeconds: Long, count: Int) =
        (0 until count).map { at(fromMeters + it * 100.0, fromSeconds + it * 5L, speed = 20f) }

    @Test
    fun driveThatEndsAtCarSpeedIsLeftAlone() {
        val route = driving(0.0, 0, 10)
        val end = IdleTail.find(route)
        assertFalse(end.trims(route.size))
        assertEquals(route.last().timeMillis, end.endTimeMillis)
        assertEquals(0.0, end.tailMeters, 0.0)
    }

    @Test
    fun walkingAwayFromTheCarIsCutOff() {
        val drive = driving(0.0, 0, 10) // last fix at 45 s, 900 m
        val parking = listOf(at(920.0, 50, speed = 3f)) // rolling into the spot
        // Then walking off at 1.4 m/s; a point saved every ~15 m for 3 minutes.
        val walk = (1..16).map { at(920.0 + it * 15.0, 50L + it * 11L, speed = 1.4f) }
        val end = IdleTail.find(drive + parking + walk)
        assertEquals(drive.size + 1, end.keepCount)
        assertEquals(50_000L, end.endTimeMillis)
        assertEquals(16 * 15.0, end.tailMeters, 0.5)
    }

    @Test
    fun gpsWanderWhileParkedIsCutOff() {
        val drive = driving(0.0, 0, 10)
        // Parked in a garage: 30 m hops with no speed and poor accuracy, minutes apart.
        val wander = listOf(
            at(930.0, 120, speed = null, accuracy = 25f),
            at(900.0, 300, speed = null, accuracy = 30f),
            at(935.0, 520, speed = null, accuracy = 25f),
        )
        val end = IdleTail.find(drive + wander)
        assertEquals(drive.size, end.keepCount)
        assertEquals(drive.last().timeMillis, end.endTimeMillis)
        assertTrue(end.tailMeters > 90)
    }

    @Test
    fun missingSpeedFallsBackToDistanceOverTime() {
        // No GPS speed at all, but clearly driving: 100 m every 5 s.
        val drive = (0 until 10).map { at(it * 100.0, it * 5L, speed = null) }
        val walk = (1..5).map { at(900.0 + it * 15.0, 45L + it * 11L, speed = null) }
        val end = IdleTail.find(drive + walk)
        assertEquals(drive.size, end.keepCount)
        assertEquals(drive.last().timeMillis, end.endTimeMillis)
    }

    @Test
    fun routeWithNoCarSpeedIsNotTouched() {
        val slow = (0 until 10).map { at(it * 15.0, it * 10L, speed = 1.5f) }
        assertFalse(IdleTail.find(slow).trims(slow.size))
    }

    @Test
    fun emptyAndSinglePointRoutesAreNotTouched() {
        assertEquals(0, IdleTail.find(emptyList()).keepCount)
        val one = listOf(at(0.0, 0, speed = 0f))
        assertFalse(IdleTail.find(one).trims(1))
    }

    @Test
    fun trimmingTwiceChangesNothing() {
        val route = driving(0.0, 0, 10) + at(920.0, 50, speed = 3f) +
            (1..5).map { at(920.0 + it * 15.0, 50L + it * 11L, speed = 1.4f) }
        val first = IdleTail.find(route)
        val kept = route.take(first.keepCount)
        assertFalse(IdleTail.find(kept).trims(kept.size))
    }

    @Test
    fun aSingleSpeedSpikeWhileWalkingDoesNotCount() {
        val drive = driving(0.0, 0, 10)
        val walk = (1..10).map { at(900.0 + it * 15.0, 45L + it * 11L, speed = if (it == 6) 6f else 1.4f) }
        val end = IdleTail.find(drive + walk)
        assertEquals(drive.size, end.keepCount)
    }
}
