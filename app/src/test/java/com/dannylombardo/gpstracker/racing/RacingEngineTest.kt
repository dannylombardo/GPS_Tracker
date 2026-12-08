package com.dannylombardo.gpstracker.racing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

class RacingEngineTest {

    /** A car that pulls hard then less hard as speed builds, like a real one: a(t) = a0·e^(−t/τ). */
    private class Car(val launch: Double, val a0: Double = 7.0, val tau: Double = 12.0) {
        fun accel(t: Double) = if (t < launch) 0.0 else a0 * exp(-(t - launch) / tau)
        fun speed(t: Double) = if (t < launch) 0.0 else a0 * tau * (1 - exp(-(t - launch) / tau))
        fun dist(t: Double): Double {
            if (t < launch) return 0.0
            val s = t - launch
            return a0 * tau * (s - tau * (1 - exp(-s / tau)))
        }

        /** Exact time to reach speed v. */
        fun timeToSpeed(v: Double) = -tau * kotlin.math.ln(1 - v / (a0 * tau))

        /** Exact time to cover d metres, by bisection. */
        fun timeToDist(d: Double): Double {
            var lo = 0.0
            var hi = 200.0
            repeat(100) {
                val mid = (lo + hi) / 2
                if (dist(launch + mid) < d) lo = mid else hi = mid
            }
            return lo
        }
    }

    private fun fixes(car: Car, hz: Double, from: Double, to: Double, phase: Double = 0.0): List<Fix> {
        val out = mutableListOf<Fix>()
        var t = from + phase
        while (t <= to) {
            // Heading north from (45, -75).
            val lat = 45.0 + car.dist(t) / 111_195.0
            out += Fix(t, lat, -75.0, car.speed(t), 0.2, 3.0, 100.0)
            t += 1 / hz
        }
        return out
    }

    private fun accel(car: Car, from: Double, to: Double, noise: Double = 0.0): List<Accel> {
        val out = mutableListOf<Accel>()
        var t = from
        var i = 0
        while (t <= to) {
            val wobble = noise * sin(i * 2.1) // engine buzz, deterministic
            out += Accel(t, kotlin.math.abs(car.accel(t) + wobble) + 0.05)
            t += 0.02
            i++
        }
        return out
    }

    @Test
    fun tenHertzWithoutAccelerometerIsWithinAHundredth() {
        val car = Car(launch = 10.37)
        val result = RunAnalysis.analyze(fixes(car, 10.0, 5.0, 40.0), emptyList(), rollout = false)!!
        assertEquals(car.timeToSpeed(100 * KMH), result.metric("0-100kmh")!!.seconds, 0.02)
        assertEquals(car.timeToSpeed(60 * MPH), result.metric("0-60mph")!!.seconds, 0.02)
        assertEquals(car.timeToDist(MILE / 4), result.metric("1/4mi")!!.seconds, 0.03)
        assertEquals(car.speed(car.launch + car.timeToDist(MILE / 4)), result.metric("1/4mi")!!.speed!!, 0.2)
        assertEquals(10.0, result.gpsHz, 0.5)
    }

    @Test
    fun oneHertzIsHelpedByTheAccelerometer() {
        val car = Car(launch = 10.63)
        val gps = fixes(car, 1.0, 5.0, 40.0, phase = 0.21)
        val plain = RunAnalysis.analyze(gps, emptyList(), rollout = false)!!
        val fused = RunAnalysis.analyze(gps, accel(car, 5.0, 40.0, noise = 0.4), rollout = false)!!
        val truth = car.timeToSpeed(100 * KMH)
        val plainErr = kotlin.math.abs(plain.metric("0-100kmh")!!.seconds - truth)
        val fusedErr = kotlin.math.abs(fused.metric("0-100kmh")!!.seconds - truth)
        assertTrue(fused.accelUsed)
        println("1 Hz 0-100 error: plain $plainErr s, fused $fusedErr s")
        assertTrue("fused $fusedErr should beat plain $plainErr", fusedErr < plainErr)
        assertEquals(truth, fused.metric("0-100kmh")!!.seconds, 0.05)
        assertEquals(car.timeToDist(60 * FOOT), fused.metric("60ft")!!.seconds, 0.05)
        assertEquals(car.launch, fused.launchT, 0.04)
    }

    @Test
    fun rolloutTakesOffTheFirstFoot() {
        val car = Car(launch = 3.0)
        val gps = fixes(car, 10.0, 0.0, 30.0)
        val plain = RunAnalysis.analyze(gps, emptyList(), rollout = false)!!
        val rolled = RunAnalysis.analyze(gps, emptyList(), rollout = true)!!
        val footTime = car.timeToDist(FOOT)
        assertEquals(footTime, plain.metric("0-60mph")!!.seconds - rolled.metric("0-60mph")!!.seconds, 0.02)
        assertTrue(rolled.rollout)
    }

    @Test
    fun rangesAndBrakingAreTimed() {
        // Accelerate at 5 m/s² to 40 m/s, then brake at 9 m/s² to a stop.
        val fixes = mutableListOf<Fix>()
        val launch = 2.0
        val accelEnd = launch + 8.0
        var t = 0.0
        var d = 0.0
        while (t < 20.0) {
            val v = when {
                t < launch -> 0.0
                t < accelEnd -> 5.0 * (t - launch)
                else -> (40.0 - 9.0 * (t - accelEnd)).coerceAtLeast(0.0)
            }
            fixes += Fix(t, 45.0 + d / 111_195.0, -75.0, v)
            d += v * 0.1
            t += 0.1
        }
        val r = RunAnalysis.analyze(fixes, emptyList(), rollout = false)!!
        assertEquals((120 - 80) * KMH / 5.0, r.metric("80-120kmh")!!.seconds, 0.02)
        val brake = r.metric("100-0kmh")!!
        val v0 = 100 * KMH
        assertEquals(v0 / 9.0, brake.seconds, 0.05)
        assertEquals(v0 * v0 / (2 * 9.0), brake.meters!!, 0.5)
        assertEquals(5.0 / G, r.peakG, 0.02)
        assertNull(r.metric("0-200kmh"))
    }

    @Test
    fun sessionFindsReadyLaunchAndFinish() {
        val car = Car(launch = 20.0, a0 = 6.0)
        val session = DragSession(rollout = false)
        val phases = mutableListOf<DragSession.Phase>()
        var launched = false
        var finished: RunResult? = null
        var t = 10.0
        while (t < 60.0) {
            // Accelerate for 15 s then brake to a stop.
            val v = if (t < 35.0) car.speed(t) else (car.speed(35.0) - 8.0 * (t - 35.0)).coerceAtLeast(0.0)
            when (val e = session.onFix(Fix(t, 45.0, -75.0, v, accuracy = 4.0))) {
                DragSession.Event.Launched -> launched = true
                is DragSession.Event.Finished -> finished = e.result
                else -> Unit
            }
            phases += session.phase
            t += 0.1
        }
        assertTrue(DragSession.Phase.Ready in phases)
        assertTrue(launched)
        assertNotNull(finished)
        assertEquals(car.timeToSpeed(100 * KMH), finished!!.metric("0-100kmh")!!.seconds, 0.02)
        assertNotNull(finished.metric("100-0kmh"))
        assertEquals(DragSession.Phase.Ready, session.phase)
    }

    @Test
    fun aCreepIsNotARun() {
        val session = DragSession(rollout = false)
        var discarded = false
        var t = 0.0
        while (t < 20.0) {
            val v = if (t in 5.0..8.0) 3.0 else 0.0
            if (session.onFix(Fix(t, 45.0, -75.0, v)) == DragSession.Event.Discarded) discarded = true
            t += 0.5
        }
        assertTrue(discarded)
    }

    @Test
    fun rollOnTimesAClimbThroughTheRange() {
        val def = Metrics.def("80-120kmh")!!
        val session = RollOnSession(def)
        var result: RunResult? = null
        var t = 0.0
        while (t < 30.0) {
            val v = if (t < 10) 70 * KMH else 70 * KMH + 3.0 * (t - 10)
            session.onFix(Fix(t, 45.0, -75.0, v))?.let { result = it }
            t += 1.0
        }
        assertEquals(40 * KMH / 3.0, result!!.metric("80-120kmh")!!.seconds, 0.02)
    }

    // --- Lap timing ---

    /** Laps of a 400 m-radius circle starting at the bottom, going anticlockwise (east at the start). */
    private fun circleFixes(speed: Double, hz: Double, laps: Int, startT: Double = 0.0, speedOf: ((Double) -> Double)? = null): List<Fix> {
        val r = 400.0
        val lat0 = 45.0
        val lon0 = -75.0
        val frame = LocalFrame(lat0, lon0)
        val out = mutableListOf<Fix>()
        var t = startT
        var angle = -Math.PI / 2 - 0.3 // a little before the line
        val end = -Math.PI / 2 + laps * 2 * Math.PI + 0.3
        while (angle < end) {
            val v = speedOf?.invoke(angle) ?: speed
            val x = r * cos(angle)
            val y = r * sin(angle) + r
            out += Fix(t, lat0 + y / (frame.y(lat0 + 1) - frame.y(lat0)), lon0 + x / (frame.x(lon0 + 1) - frame.x(lon0)), v)
            val dt = 1 / hz
            angle += v * dt / r
            t += dt
        }
        return out
    }

    @Test
    fun lapsAreTimedAtOneHertz() {
        val v = 30.0
        val timer = LapTimer(Gate(45.0, -75.0, 90.0))
        val events = circleFixes(v, 1.0, 3, startT = 0.37).flatMap { timer.onFix(it) }
        val lapTime = 2 * Math.PI * 400 / v
        assertTrue(events.first() is LapTimer.Event.LapStarted)
        assertEquals(3, timer.laps.size)
        timer.laps.forEach { assertEquals(lapTime, it.time, 0.02) }
    }

    @Test
    fun crossingTimeAllowsForBraking() {
        val timer = LapTimer(Gate(45.0, -75.0, 0.0))
        // Braking at 10 m/s² from 40 to 30 m/s over one second: covers 35 m. Line 20 m in.
        val a = Fix(0.0, 45.0 - 15.0 / 111_195.0, -75.0, 40.0)
        val b = Fix(1.0, 45.0 + 20.0 / 111_195.0, -75.0, 30.0)
        val (t, _) = timer.crossing(Gate(45.0, -75.0, 0.0), a, b)!!
        // 15 = 40τ − 5τ²  →  τ = (40 − √(1600 − 300)) / 10
        assertEquals((40 - sqrt(1300.0)) / 10, t, 0.002)
    }

    @Test
    fun deltaShowsTimeLostOnASlowerLap() {
        val timer = LapTimer(Gate(45.0, -75.0, 90.0), splits = listOf(Gate(45.0 + 800 / 111_195.0, -75.0, 270.0)))
        // Lap 1 at 30 m/s, lap 2 at 25 m/s.
        val r = 400.0
        val fixes = circleFixes(0.0, 2.0, 2) { angle -> if (angle < -Math.PI / 2 + 2 * Math.PI) 30.0 else 25.0 }
        var maxDelta = 0.0
        for (f in fixes) {
            timer.onFix(f)
            if (timer.laps.size == 1) timer.delta?.let { maxDelta = maxOf(maxDelta, it) }
        }
        assertEquals(2, timer.laps.size)
        val lap1 = 2 * Math.PI * r / 30.0
        assertEquals(lap1, timer.laps[0].time, 0.03)
        assertEquals(2, timer.laps[0].sectors.size)
        assertEquals(lap1 / 2, timer.laps[0].sectors[0], 0.05)
        // Halfway round the slower lap you're behind by (π·400)(1/25 − 1/30) ≈ 8.4 s.
        assertTrue("delta $maxDelta", maxDelta > 7.0)
    }

    @Test
    fun codecRoundTrips() {
        val m = listOf(Metric("0-60mph", 4.321, 26.8, 40.0), Metric("1/4mi", 12.5))
        assertEquals(m, RacingCodec.metrics(RacingCodec.metrics(m)))
        val g = listOf(Gate(45.123456789, -75.987654321, null, 25.0), Gate(1.0, 2.0, 90.5, 15.0))
        assertEquals(g, RacingCodec.gates(RacingCodec.gates(g)))
        assertEquals(listOf(PathPoint(1.5, -2.0, 0.25)), RacingCodec.path(RacingCodec.path(listOf(PathPoint(1.5, -2.0, 0.25)))))
    }
}
