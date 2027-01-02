package com.dannylombardo.gpstracker.tracking

import org.junit.Assert.assertEquals
import org.junit.Test

class ExitWatchTest {
    private val signal = 1_000_000L
    private val grace = 120_000L
    private fun bt(carryOn: Boolean = false) = ExitWatch(signal, fromBluetooth = true, graceMillis = grace, carryOn = carryOn)
    private val sensors = ExitWatch(signal, fromBluetooth = false, graceMillis = 180_000L)

    @Test
    fun walkingAwayAfterBluetoothDropEndsAtTheDrop() {
        val verdict = bt().decide(signal + 30_000, lastDrivingMillis = signal - 10_000, stepsSinceSignal = 15)
        assertEquals(ExitVerdict.End(signal), verdict)
    }

    @Test
    fun fewStepsInTheCarDontCount() {
        assertEquals(ExitVerdict.Wait, bt().decide(signal + 30_000, signal - 10_000, stepsSinceSignal = 4))
    }

    @Test
    fun stepsWhileStillDrivingDontEndIt() {
        // Bumpy road counted steps, but GPS saw driving seconds ago.
        val verdict = bt().decide(signal + 60_000, lastDrivingMillis = signal + 55_000, stepsSinceSignal = 20)
        assertEquals(ExitVerdict.StillDriving, verdict)
    }

    @Test
    fun carKeepsDrivingAfterDropMeansPassengerTookBluetooth() {
        assertEquals(ExitVerdict.StillDriving, bt().decide(signal + 50_000, signal + 45_000, stepsSinceSignal = 0))
    }

    @Test
    fun rollingIntoTheSpotStillEndsAtTheDrop() {
        // Driving speed within 30 s of the drop is pulling into the spot.
        val verdict = bt().decide(signal + grace, lastDrivingMillis = signal + 20_000, stepsSinceSignal = null)
        assertEquals(ExitVerdict.End(signal + 20_000), verdict)
    }

    @Test
    fun noStepCounterEndsAfterGrace() {
        assertEquals(ExitVerdict.Wait, bt().decide(signal + 60_000, signal - 5_000, null))
        assertEquals(ExitVerdict.End(signal), bt().decide(signal + grace, signal - 5_000, null))
    }

    @Test
    fun afterAFalseDropOnlyWalkingEndsTheDrive() {
        val watch = bt(carryOn = true)
        // A long red light: no timer end.
        assertEquals(ExitVerdict.Wait, watch.decide(signal + 10 * 60_000, signal - 1_000, stepsSinceSignal = 0))
        // Parked and walked off: ends, and the idle trim finds the end.
        assertEquals(ExitVerdict.End(null), watch.decide(signal + 10 * 60_000, signal - 1_000, stepsSinceSignal = 30))
    }

    @Test
    fun sensorExitEndsWithoutFixedEndTime() {
        assertEquals(ExitVerdict.Wait, sensors.decide(signal + 60_000, signal - 1_000, 0))
        assertEquals(ExitVerdict.End(null), sensors.decide(signal + 180_000, signal - 1_000, 0))
        assertEquals(ExitVerdict.End(null), sensors.decide(signal + 40_000, signal - 1_000, 14))
    }
}
