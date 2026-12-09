package com.dannylombardo.gpstracker.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveExitTest {

    private val metersPerDegreeLat = 111_195.0

    private fun fixAt(northMeters: Double, seconds: Long, speed: Float?) =
        Fix(
            latitude = 45.0 + northMeters / metersPerDegreeLat,
            longitude = -75.0,
            timeMillis = seconds * 1000,
            accuracyMeters = 5f,
            speedMetersPerSecond = speed,
        )

    /** Drives at 15 m/s for [driveSeconds], then stands still until [endSeconds]. */
    private fun tracker(driveSeconds: Long, endSeconds: Long): TripDistanceTracker {
        val tracker = TripDistanceTracker(startTimeMillis = 0)
        var t = 0L
        while (t <= driveSeconds) {
            tracker.add(fixAt(t * 15.0, t, 15f))
            t += 5
        }
        while (t <= endSeconds) {
            tracker.add(fixAt(driveSeconds * 15.0, t, 0f))
            t += 5
        }
        return tracker
    }

    @Test
    fun passengerTakingBluetoothMidDriveDoesNotEndIt() {
        // Bluetooth drops 10 minutes in; the car keeps driving for another 10.
        val tracker = tracker(driveSeconds = 1_200, endSeconds = 1_200)
        assertFalse(DriveExit.shouldEnd(signalAtMillis = 600_000, lastDrivingMillis = tracker.lastDrivingMillis))
    }

    @Test
    fun parkingAndTurningTheCarOffEndsIt() {
        // Parked at 10 minutes, Bluetooth drops 20 s later as the engine goes off.
        val tracker = tracker(driveSeconds = 600, endSeconds = 800)
        assertEquals(600_000L, tracker.lastDrivingMillis)
        assertTrue(DriveExit.shouldEnd(signalAtMillis = 620_000, lastDrivingMillis = tracker.lastDrivingMillis))
    }

    @Test
    fun rollingIntoTheSpotJustAfterTheSignalStillEnds() {
        assertTrue(DriveExit.shouldEnd(signalAtMillis = 600_000, lastDrivingMillis = 620_000))
    }

    @Test
    fun walkingAwayDoesNotCountAsDriving() {
        val tracker = TripDistanceTracker(startTimeMillis = 0)
        tracker.add(fixAt(0.0, 0, 15f))
        tracker.add(fixAt(75.0, 5, 15f))
        // Walking at 1.5 m/s for two minutes after getting out.
        for (i in 1..24) tracker.add(fixAt(75.0 + i * 7.5, 5 + i * 5L, 1.5f))
        assertEquals(5_000L, tracker.lastDrivingMillis)
    }

    @Test
    fun oneFastGpsSpikeDoesNotCountAsDriving() {
        val tracker = TripDistanceTracker(startTimeMillis = 0)
        tracker.add(fixAt(0.0, 0, 0f))
        tracker.add(fixAt(0.0, 5, 0f))
        tracker.add(fixAt(10.0, 10, 12f))
        tracker.add(fixAt(10.0, 15, 0f))
        assertEquals(0L, tracker.lastDrivingMillis)
    }
}
