package com.dannylombardo.gpstracker.racing

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A timing line across the track: centred on [lat]/[lon], at right angles to the
 * direction of travel [bearing] (degrees, 0 = north; null until the first crossing
 * tells us), reaching [halfWidth] metres either side.
 */
data class Gate(val lat: Double, val lon: Double, val bearing: Double?, val halfWidth: Double = 25.0)

/** Flat metres east/north around a reference point; fine over a few kilometres. */
class LocalFrame(val lat0: Double, val lon0: Double) {
    private val kx = cos(Math.toRadians(lat0)) * EARTH * Math.PI / 180
    private val ky = EARTH * Math.PI / 180
    fun x(lon: Double) = (lon - lon0) * kx
    fun y(lat: Double) = (lat - lat0) * ky

    companion object {
        const val EARTH = 6_371_008.8
    }
}

data class Lap(
    val number: Int,
    /** Seconds, start line to start line. */
    val time: Double,
    /** Sector times in seconds, in order; the last one ends at the start/finish line. */
    val sectors: List<Double>,
    val topSpeed: Double,
    val minSpeed: Double,
    /** The lap's path: local x, y metres and seconds into the lap. */
    val path: List<PathPoint>,
)

data class PathPoint(val x: Double, val y: Double, val t: Double)

/**
 * Live lap timing. Each satellite fix is a short segment from the one before; where it
 * crosses a timing line we work out the exact moment along it, allowing for the car
 * speeding up or slowing down between the two readings, so laps come out to a few
 * hundredths even with one fix a second. The running gap to your best lap compares where
 * you are now with the same spot on that lap.
 */
class LapTimer(
    start: Gate,
    splits: List<Gate> = emptyList(),
    /** A best lap from an earlier session, so the gap works from the first lap. */
    reference: List<PathPoint>? = null,
    referenceTime: Double? = null,
    private val minLap: Double = 12.0,
) {
    val frame = LocalFrame(start.lat, start.lon)
    private var startGate = start
    private val splitGates = splits.toMutableList()

    val laps = mutableListOf<Lap>()
    var lapStartT: Double? = null
        private set
    /** Sector times so far in the lap in progress. */
    val currentSectors = mutableListOf<Double>()
    private var sectorStartT: Double? = null
    private var nextSplit = 0
    private var prev: Fix? = null
    private val path = mutableListOf<PathPoint>()
    private var lapTop = 0.0
    private var lapMin = Double.MAX_VALUE

    var bestPath: List<PathPoint>? = reference
        private set
    var bestTime: Double? = referenceTime
        private set
    /** Best time for each sector, from any lap. */
    val bestSectors = mutableListOf<Double>()

    /** Seconds ahead (negative) or behind (positive) the best lap at this point, or null. */
    var delta: Double? = null
        private set
    private var refIndex = 0

    val gate: Gate get() = startGate
    val splits: List<Gate> get() = splitGates

    sealed interface Event {
        data object LapStarted : Event
        data class Sector(val index: Int, val time: Double) : Event
        data class LapDone(val lap: Lap, val best: Boolean) : Event
    }

    /** Starts lap 1 right now, for a line dropped as the car crossed it. */
    fun startLapAt(fix: Fix) {
        prev = fix
        lapStartT = fix.t
        sectorStartT = fix.t
        currentSectors.clear()
        nextSplit = 0
        path.clear()
        path += PathPoint(frame.x(fix.lon), frame.y(fix.lat), 0.0)
        refIndex = 0
        lapTop = fix.speed
        lapMin = Double.MAX_VALUE
    }

    fun addSplit(gate: Gate) {
        splitGates += gate
    }

    fun onFix(fix: Fix): List<Event> {
        val p = prev
        prev = fix
        if (p == null || fix.t <= p.t || fix.t - p.t > MAX_GAP) return emptyList()
        val events = mutableListOf<Event>()
        val lapStart = lapStartT

        // Splits, in order, only while a lap is running.
        if (lapStart != null && nextSplit < splitGates.size) {
            val g = splitGates[nextSplit]
            val c = crossing(g, p, fix)
            if (c != null) {
                if (g.bearing == null) splitGates[nextSplit] = g.copy(bearing = c.second)
                val s = c.first - (sectorStartT ?: lapStart)
                currentSectors += s
                events += Event.Sector(currentSectors.size - 1, s)
                sectorStartT = c.first
                nextSplit++
            }
        }

        val sf = crossing(startGate, p, fix)
        if (sf != null && (lapStart == null || sf.first - lapStart >= minLap)) {
            if (startGate.bearing == null) startGate = startGate.copy(bearing = sf.second)
            val t = sf.first
            if (lapStart != null) {
                val time = t - lapStart
                val last = t - (sectorStartT ?: lapStart)
                val sectors = if (splitGates.isNotEmpty()) currentSectors + last else emptyList()
                // Close the path exactly on the line.
                val f = (t - p.t) / (fix.t - p.t)
                path += PathPoint(lerp(frame.x(p.lon), frame.x(fix.lon), f), lerp(frame.y(p.lat), frame.y(fix.lat), f), time)
                val lap = Lap(laps.size + 1, time, sectors, max(lapTop, interpolatedSpeed(p, fix, t)), lapMin, path.toList())
                laps += lap
                val isBest = bestTime == null || time < bestTime!!
                if (isBest) {
                    bestTime = time
                    bestPath = lap.path
                }
                sectors.forEachIndexed { i, s ->
                    if (i < bestSectors.size) bestSectors[i] = minOf(bestSectors[i], s) else bestSectors += s
                }
                events += Event.LapDone(lap, isBest)
            } else {
                events += Event.LapStarted
            }
            lapStartT = t
            sectorStartT = t
            currentSectors.clear()
            nextSplit = 0
            path.clear()
            refIndex = 0
            lapTop = 0.0
            lapMin = Double.MAX_VALUE
            val f = (t - p.t) / (fix.t - p.t)
            path += PathPoint(lerp(frame.x(p.lon), frame.x(fix.lon), f), lerp(frame.y(p.lat), frame.y(fix.lat), f), 0.0)
        }

        val running = lapStartT
        if (running != null) {
            val x = frame.x(fix.lon)
            val y = frame.y(fix.lat)
            val elapsed = fix.t - running
            if (path.isEmpty() || elapsed > path.last().t) path += PathPoint(x, y, elapsed)
            lapTop = max(lapTop, fix.speed)
            if (elapsed > 3) lapMin = minOf(lapMin, fix.speed)
            delta = bestPath?.let { ref -> gapTo(ref, x, y, elapsed) }
        }
        return events
    }

    /**
     * Where the segment [a] to [b] crosses [gate], and when: the time on the fix clock and
     * the travel bearing. Null if it doesn't cross (or crosses backwards).
     */
    fun crossing(gate: Gate, a: Fix, b: Fix): Pair<Double, Double>? {
        val f = LocalFrame(gate.lat, gate.lon)
        val ax = f.x(a.lon)
        val ay = f.y(a.lat)
        val bx = f.x(b.lon)
        val by = f.y(b.lat)
        val travel = Math.toDegrees(atan2(bx - ax, by - ay)).let { if (it < 0) it + 360 else it }
        val bearing = gate.bearing ?: travel
        val nx = sin(Math.toRadians(bearing))
        val ny = cos(Math.toRadians(bearing))
        val s1 = ax * nx + ay * ny
        val s2 = bx * nx + by * ny
        if (!(s1 < 0 && s2 >= 0)) return null
        val frac = -s1 / (s2 - s1)
        val cx = ax + (bx - ax) * frac
        val cy = ay + (by - ay) * frac
        // Sideways from the gate's centre, along the line.
        val lateral = abs(cx * ny - cy * nx)
        if (lateral > gate.halfWidth) return null
        return timeAlong(a, b, frac) to travel
    }

    /**
     * The moment the car was [frac] of the way from [a] to [b]. With speeds at both ends,
     * the car is taken to change speed steadily over the gap, so a car braking into the
     * line reaches it later than a straight split of the time would say.
     */
    fun timeAlong(a: Fix, b: Fix, frac: Double): Double {
        val dt = b.t - a.t
        val v1 = a.speed
        val v2 = b.speed
        if (v1 + v2 < 0.5) return a.t + frac * dt
        val total = (v1 + v2) / 2 * dt
        val d = frac * total
        val acc = (v2 - v1) / dt
        val tau = if (abs(acc) < 1e-6) {
            d / v1
        } else {
            // v1·τ + ½·acc·τ² = d
            val disc = v1 * v1 + 2 * acc * d
            if (disc <= 0) frac * dt else (-v1 + sqrt(disc)) / acc
        }
        return a.t + tau.coerceIn(0.0, dt)
    }

    private fun interpolatedSpeed(a: Fix, b: Fix, t: Double): Double = a.speed + (b.speed - a.speed) * ((t - a.t) / (b.t - a.t))

    /** Compares this point with the nearest spot on [ref]: time now minus the best lap's time there. */
    private fun gapTo(ref: List<PathPoint>, x: Double, y: Double, elapsed: Double): Double? {
        if (ref.size < 2) return null
        // Search near where we matched last, so crossovers and hairpins don't jump ahead.
        val from = max(0, refIndex - 5)
        val to = minOf(ref.size - 2, refIndex + 60)
        var best = Double.MAX_VALUE
        var bestT = 0.0
        var bestI = refIndex
        for (i in from..to) {
            val p = ref[i]
            val q = ref[i + 1]
            val dx = q.x - p.x
            val dy = q.y - p.y
            val len2 = dx * dx + dy * dy
            val u = if (len2 == 0.0) 0.0 else (((x - p.x) * dx + (y - p.y) * dy) / len2).coerceIn(0.0, 1.0)
            val d = hypot(p.x + u * dx - x, p.y + u * dy - y)
            if (d < best) {
                best = d
                bestT = p.t + (q.t - p.t) * u
                bestI = i
            }
        }
        if (best > MAX_OFF_LINE) return null
        refIndex = bestI
        return elapsed - bestT
    }

    private fun lerp(a: Double, b: Double, f: Double) = a + (b - a) * f

    companion object {
        const val MAX_GAP = 3.0
        const val MAX_OFF_LINE = 40.0
    }
}
