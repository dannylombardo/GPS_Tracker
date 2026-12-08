package com.dannylombardo.gpstracker.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedSmootherTest {

    /** Runs the smoother at 60 frames a second from [from] to [to], returning every frame's value. */
    private fun frames(s: SpeedSmoother, from: Long, to: Long): List<Double> {
        val out = mutableListOf<Double>()
        var t = from
        while (t <= to) {
            out += s.step(t)!!
            t += 16
        }
        return out
    }

    @Test
    fun firstReadingShowsStraightAway() {
        val s = SpeedSmoother()
        s.onReading(20.0, 0)
        assertEquals(20.0, s.step(0)!!, 1e-9)
    }

    @Test
    fun accelerationGlidesWithoutJumps() {
        val s = SpeedSmoother()
        // Speeding up 2 m/s every second, one reading a second.
        val shown = mutableListOf<Double>()
        for (i in 0..10) {
            s.onReading(10.0 + 2 * i, i * 1000L)
            shown += frames(s, i * 1000L, i * 1000L + 999)
        }
        // No frame-to-frame step bigger than a fraction of a km/h.
        val biggest = shown.zipWithNext { a, b -> b - a }.maxOf { kotlin.math.abs(it) }
        assertTrue("biggest step $biggest m/s", biggest < 0.15)
        // Never goes backwards while speeding up.
        assertTrue(shown.drop(60).zipWithNext().all { (a, b) -> b >= a - 1e-9 })
        // Keeps up: within 1 m/s of the real speed by the end.
        assertEquals(30.0 + 2 * 0.999, shown.last(), 1.0)
    }

    @Test
    fun steadySpeedStaysPut() {
        val s = SpeedSmoother()
        for (i in 0..5) s.onReading(25.0, i * 1000L)
        frames(s, 5_000, 8_000).forEach { assertEquals(25.0, it, 1e-6) }
    }

    @Test
    fun aLateReadingDoesNotRunAway() {
        val s = SpeedSmoother()
        s.onReading(10.0, 0)
        s.onReading(15.0, 1000)
        // GPS goes quiet for 10 s: the guess stops after 1.5 s of carrying on.
        assertEquals(22.5, s.predicted(11_000)!!, 1e-9)
    }

    @Test
    fun brakingNeverGoesBelowZero() {
        val s = SpeedSmoother()
        s.onReading(4.0, 0)
        s.onReading(0.5, 1000)
        assertEquals(0.0, s.predicted(2_500)!!, 1e-9)
    }

    @Test
    fun noSpeedClearsTheReadout() {
        val s = SpeedSmoother()
        s.onReading(10.0, 0)
        s.onReading(null, 1000)
        assertNull(s.step(1000))
    }
}
