package com.dannylombardo.gpstracker.racing

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * One satellite fix. [t] is seconds on the phone's monotonic clock (the fix's own
 * timestamp, not when it reached us). [speed] is the receiver's Doppler speed in m/s,
 * which is far more precise than speed worked out from positions.
 */
data class Fix(
    val t: Double,
    val lat: Double,
    val lon: Double,
    val speed: Double,
    val speedAccuracy: Double? = null,
    val accuracy: Double? = null,
    val altitude: Double? = null,
    val bearing: Double? = null,
)

/** Horizontal acceleration (gravity removed), magnitude in m/s², at [t] seconds on the same clock as [Fix.t]. */
data class Accel(val t: Double, val a: Double)

const val MPH = 0.44704
const val KMH = 1 / 3.6
const val FOOT = 0.3048
const val MILE = 1609.344
const val G = 9.80665

/** What a run is timed on. */
enum class MetricKind { Speed, Range, Distance, Braking }

/**
 * One timed figure, e.g. 0-60 mph or 1/4 mile. Speeds are m/s, distances metres.
 * Speed and Range go from [from] up to [to]; Braking from [from] down to a stop; Distance covers [to] metres.
 */
data class MetricDef(val id: String, val label: String, val kind: MetricKind, val from: Double, val to: Double)

object Metrics {
    val all = listOf(
        MetricDef("0-30mph", "0-30 mph", MetricKind.Speed, 0.0, 30 * MPH),
        MetricDef("0-60mph", "0-60 mph", MetricKind.Speed, 0.0, 60 * MPH),
        MetricDef("0-100kmh", "0-100 km/h", MetricKind.Speed, 0.0, 100 * KMH),
        MetricDef("0-100mph", "0-100 mph", MetricKind.Speed, 0.0, 100 * MPH),
        MetricDef("0-200kmh", "0-200 km/h", MetricKind.Speed, 0.0, 200 * KMH),
        MetricDef("60ft", "60 ft", MetricKind.Distance, 0.0, 60 * FOOT),
        MetricDef("1/8mi", "1/8 mile", MetricKind.Distance, 0.0, MILE / 8),
        MetricDef("1/4mi", "1/4 mile", MetricKind.Distance, 0.0, MILE / 4),
        MetricDef("1/2mi", "1/2 mile", MetricKind.Distance, 0.0, MILE / 2),
        MetricDef("60-100kmh", "60-100 km/h", MetricKind.Range, 60 * KMH, 100 * KMH),
        MetricDef("80-120kmh", "80-120 km/h", MetricKind.Range, 80 * KMH, 120 * KMH),
        MetricDef("100-200kmh", "100-200 km/h", MetricKind.Range, 100 * KMH, 200 * KMH),
        MetricDef("60-130mph", "60-130 mph", MetricKind.Range, 60 * MPH, 130 * MPH),
        MetricDef("60-0mph", "60-0 mph", MetricKind.Braking, 60 * MPH, 0.0),
        MetricDef("100-0kmh", "100-0 km/h", MetricKind.Braking, 100 * KMH, 0.0),
    )

    private val byId = all.associateBy { it.id }
    fun def(id: String): MetricDef? = byId[id]

    /** The roll-on ranges you can time without stopping first. */
    val rollOn = all.filter { it.kind == MetricKind.Range }
}

/**
 * A result: [seconds] for the figure, [speed] the trap speed at the end of a distance
 * (m/s), [meters] the distance it took (braking distance, or ground covered).
 */
data class Metric(val id: String, val seconds: Double, val speed: Double? = null, val meters: Double? = null)

/** A point of a run's speed trace: seconds since the start, m/s, metres since launch. */
data class TracePoint(val t: Double, val speed: Double, val distance: Double)

data class RunResult(
    /** Launch time on the fix clock. */
    val launchT: Double,
    val rollout: Boolean,
    val metrics: List<Metric>,
    val peakSpeed: Double,
    /** Hardest acceleration over a quarter second, in g. */
    val peakG: Double,
    /** Average road grade over the run, percent (positive is uphill), when altitude was there. */
    val gradePercent: Double?,
    /** How many fixes per second the receiver actually gave during the run. */
    val gpsHz: Double,
    val speedAccuracy: Double?,
    val accuracy: Double?,
    /** True when the accelerometer shaped the speed between fixes. */
    val accelUsed: Boolean,
    /** 10 points a second, from the start. */
    val trace: List<TracePoint>,
    val duration: Double,
    val distance: Double,
) {
    fun metric(id: String): Metric? = metrics.firstOrNull { it.id == id }
}

/** A speed curve sampled every [step] seconds from [t0]: speed m/s and distance m since [t0]. */
class Dense(val t0: Double, val step: Double, val speed: DoubleArray, val dist: DoubleArray, val accelUsed: Boolean) {
    val size get() = speed.size
    fun time(i: Int) = t0 + i * step
    val end get() = time(size - 1)

    /** First time at or after index [from] that speed reaches [v] going up, interpolated, or null. */
    fun firstUp(v: Double, from: Int = 0): Double? {
        for (i in max(1, from) until size) {
            if (speed[i] >= v && speed[i - 1] < v) return lerpTime(i - 1, speed[i - 1], speed[i], v)
        }
        if (from == 0 && size > 0 && speed[0] >= v) return t0
        return null
    }

    /** First time distance reaches [d], interpolated, or null. */
    fun distanceAt(d: Double): Double? {
        for (i in 1 until size) {
            if (dist[i] >= d && dist[i - 1] < d) return lerpTime(i - 1, dist[i - 1], dist[i], d)
        }
        return null
    }

    fun speedAt(t: Double): Double = sample(speed, t)
    fun distAt(t: Double): Double = sample(dist, t)

    private fun sample(arr: DoubleArray, t: Double): Double {
        if (arr.isEmpty()) return 0.0
        val x = (t - t0) / step
        if (x <= 0) return arr[0]
        val i = x.toInt()
        if (i >= arr.size - 1) return arr[arr.size - 1]
        val f = x - i
        return arr[i] + (arr[i + 1] - arr[i]) * f
    }

    private fun lerpTime(i: Int, a: Double, b: Double, target: Double): Double {
        val f = if (b == a) 0.0 else ((target - a) / (b - a)).coerceIn(0.0, 1.0)
        return time(i) + f * step
    }
}

object SpeedCurve {
    const val STEP = 0.01

    /** The longest gap between fixes we'll bridge with the accelerometer. */
    private const val MAX_ACCEL_GAP = 2.5

    /**
     * Rebuilds speed every 10 ms from [fixes] (sorted by time), [from] to [to].
     *
     * Between two fixes the accelerometer gives the curve its shape: speed is integrated
     * from the first fix, then the drift left over at the second fix is spread evenly over
     * the gap so the curve passes exactly through every satellite reading. That keeps the
     * GPS's accuracy at the fixes and the accelerometer's timing in between. When the
     * accelerometer disagrees too much (phone moved, no samples) the gap is a straight line.
     */
    fun build(fixes: List<Fix>, accel: List<Accel>, from: Double = fixes.first().t, to: Double = fixes.last().t): Dense {
        val n = max(1, ((to - from) / STEP).toInt() + 1)
        val speed = DoubleArray(n)
        var usedAccel = false
        var k = 0 // accel cursor
        var fi = 0
        // Index of the fix at or before the start.
        while (fi < fixes.size - 1 && fixes[fi + 1].t <= from) fi++
        var i = 0
        while (i < n) {
            val t = from + i * STEP
            while (fi < fixes.size - 2 && fixes[fi + 1].t <= t) fi++
            val a = fixes[fi]
            val b = fixes.getOrNull(fi + 1)
            if (b == null || t <= a.t || t >= b.t) {
                speed[i] = if (b != null && t >= b.t) b.speed else a.speed
                i++
                continue
            }
            // Fill the whole stretch [i, j) that falls between fixes a and b at once.
            var j = i
            while (j < n && from + j * STEP < b.t) j++
            val shaped = shape(a, b, accel, k, from, i, j, speed)
            if (shaped) usedAccel = true
            while (k < accel.size && accel[k].t < a.t) k++
            i = j
        }
        val dist = DoubleArray(n)
        for (m in 1 until n) dist[m] = dist[m - 1] + (speed[m - 1] + speed[m]) / 2 * STEP
        return Dense(from, STEP, speed, dist, usedAccel)
    }

    /** Fills speed[i until j] between fixes [a] and [b]; returns true when the accelerometer shaped it. */
    private fun shape(a: Fix, b: Fix, accel: List<Accel>, start: Int, from: Double, i: Int, j: Int, out: DoubleArray): Boolean {
        val gap = b.t - a.t
        fun linear() {
            for (m in i until j) {
                val t = from + m * STEP
                out[m] = a.speed + (b.speed - a.speed) * ((t - a.t) / gap)
            }
        }
        val dv = b.speed - a.speed
        if (gap > MAX_ACCEL_GAP || abs(dv) < 0.25 * gap) {
            linear()
            return false
        }
        var k = start
        while (k < accel.size && accel[k].t < a.t) k++
        var count = 0
        var kk = k
        while (kk < accel.size && accel[kk].t <= b.t) {
            count++
            kk++
        }
        if (count < max(3, (gap * 8).toInt())) {
            linear()
            return false
        }
        val sign = if (dv >= 0) 1.0 else -1.0
        // Integrate the accelerometer from a to b at our own step, starting at a's speed.
        fun accelAt(t: Double): Double {
            while (k < accel.size - 1 && accel[k + 1].t <= t) k++
            val p = accel[k]
            val q = accel.getOrNull(k + 1) ?: return p.a
            if (t <= p.t) return p.a
            if (t >= q.t) return q.a
            return p.a + (q.a - p.a) * ((t - p.t) / (q.t - p.t))
        }
        val steps = max(1, (gap / STEP).toInt())
        val h = gap / steps
        val shapeSpeed = DoubleArray(steps + 1)
        shapeSpeed[0] = a.speed
        var prev = accelAt(a.t)
        for (s in 1..steps) {
            val cur = accelAt(a.t + s * h)
            shapeSpeed[s] = shapeSpeed[s - 1] + sign * (prev + cur) / 2 * h
            prev = cur
        }
        val drift = shapeSpeed[steps] - b.speed
        // If the accelerometer's change is way off the satellites', trust the satellites.
        if (abs(drift) > max(1.5, 0.5 * abs(dv))) {
            linear()
            return false
        }
        for (m in i until j) {
            val t = from + m * STEP
            val x = ((t - a.t) / h).coerceIn(0.0, steps.toDouble())
            val s = min(x.toInt(), steps - 1)
            val f = x - s
            val v = shapeSpeed[s] + (shapeSpeed[s + 1] - shapeSpeed[s]) * f
            out[m] = max(0.0, v - drift * ((t - a.t) / gap))
        }
        return true
    }
}

object RunAnalysis {
    /** Below this a fix counts as standing still (about 3 km/h). */
    const val STILL = 0.8
    /** Above this a fix counts as moving off (about 5 km/h). */
    const val MOVING = 1.4

    /**
     * When the car started moving. The satellites see it late (the first fix that shows
     * movement is already a fraction of a second in), so this goes back to where the speed
     * line meets zero, and if the accelerometer shows the shove of the launch near there
     * it uses that instead, which is exact to a few milliseconds.
     */
    fun launchTime(fixes: List<Fix>, accel: List<Accel>): Double? {
        val m = fixes.indexOfFirst { it.speed >= MOVING }
        if (m < 0) return null
        val still = (m - 1 downTo 0).firstOrNull { fixes[it].speed < STILL }
        val stillT = still?.let { fixes[it].t } ?: (fixes[m].t - 1.0)
        // Extrapolate the first moving readings back to zero speed.
        val moving = fixes.subList((still ?: (m - 1)) + 1, fixes.size).filter { it.speed > 0.3 }
        var gpsT = stillT
        if (moving.size >= 2) {
            val p = moving[0]
            val q = moving[1]
            val slope = (q.speed - p.speed) / (q.t - p.t)
            if (slope > 0.3) gpsT = p.t - p.speed / slope
        } else if (moving.size == 1) {
            gpsT = moving[0].t - moving[0].speed / 4.0
        }
        val earliest = (still?.let { s -> fixes.getOrNull(s - 1)?.t } ?: (stillT - 1.0)).coerceAtLeast(stillT - 1.5)
        gpsT = gpsT.coerceIn(earliest, fixes[m].t)

        // The accelerometer: first sustained rise above the standing noise, near the GPS estimate.
        if (accel.size >= 10) {
            val quiet = accel.filter { it.t in (stillT - 2.5)..(min(stillT, gpsT) - 0.2) }.map { it.a }.sorted()
            val floor = if (quiet.size >= 5) quiet[quiet.size / 2] else null
            if (floor != null) {
                val threshold = floor + 1.0
                val windowStart = gpsT - 0.8
                val windowEnd = fixes[m].t
                val candidates = accel.filter { it.t in windowStart..windowEnd }
                for ((idx, s) in candidates.withIndex()) {
                    if (s.a < threshold) continue
                    // Must stay up for ~0.15 s: a bump or a door isn't a launch.
                    val hold = candidates.drop(idx).takeWhile { it.t <= s.t + 0.15 }
                    if (hold.size >= 3 && hold.all { it.a >= floor + 0.6 }) {
                        // Step back to where the rise began (half the threshold).
                        val before = candidates.take(idx).lastOrNull { it.a < floor + 0.5 }
                        return before?.t ?: s.t
                    }
                }
            }
        }
        return gpsT
    }

    /**
     * Times everything in a standing-start run. [fixes] cover the run (a few still ones
     * before launch help), [accel] the same span. With [rollout], timing starts after the
     * first foot of movement, as at a drag strip.
     */
    fun analyze(fixes: List<Fix>, accel: List<Accel>, rollout: Boolean): RunResult? {
        if (fixes.size < 2) return null
        val launch = launchTime(fixes, accel) ?: return null
        val after = fixes.filter { it.t > launch + 0.02 }
        if (after.isEmpty()) return null
        val start = Fix(launch, after[0].lat, after[0].lon, 0.0, altitude = stillAltitude(fixes, launch))
        val curve = SpeedCurve.build(listOf(start) + after, accel, launch, after.last().t)
        val t0 = if (rollout) curve.distanceAt(FOOT) ?: return null else launch

        val metrics = mutableListOf<Metric>()
        for (def in Metrics.all) {
            when (def.kind) {
                MetricKind.Speed -> curve.firstUp(def.to)?.let { metrics += Metric(def.id, it - t0, curve.speedAt(it), curve.distAt(it) - curve.distAt(t0)) }
                MetricKind.Distance -> curve.distanceAt(def.to)?.let { metrics += Metric(def.id, it - t0, curve.speedAt(it), def.to) }
                MetricKind.Range -> rangeTime(curve, def)?.let { metrics += it }
                MetricKind.Braking -> brakingTime(curve, def)?.let { metrics += it }
            }
        }
        return summarize(curve, t0, launch, rollout, metrics, fixes.filter { it.t >= launch }, accel)
    }

    /** A roll-on, e.g. 80-120 km/h: the last time the car went up through [MetricDef.from] before reaching [MetricDef.to]. */
    fun rangeTime(curve: Dense, def: MetricDef): Metric? {
        val end = curve.firstUp(def.to) ?: return null
        val endIdx = ((end - curve.t0) / curve.step).toInt().coerceIn(0, curve.size - 1)
        var i = endIdx
        while (i > 0 && curve.speed[i] >= def.from) i--
        if (curve.speed[i] >= def.from) return null // was already above "from" at the start: can't time it
        val startT = curve.firstUp(def.from, i) ?: return null
        if (startT > end) return null
        return Metric(def.id, end - startT, curve.speedAt(end), curve.distAt(end) - curve.distAt(startT))
    }

    /** Braking from [MetricDef.from] to a standstill: time and distance, if the run ends stopped. */
    fun brakingTime(curve: Dense, def: MetricDef): Metric? {
        var peak = 0
        for (i in 0 until curve.size) if (curve.speed[i] > curve.speed[peak]) peak = i
        if (curve.speed[peak] < def.from) return null
        var stop = -1
        for (i in peak until curve.size) if (curve.speed[i] < 0.3) {
            stop = i
            break
        }
        if (stop < 0) return null
        var i = stop
        while (i > peak && curve.speed[i] < def.from) i--
        val s0 = curve.speed[i]
        val s1 = curve.speed[i + 1]
        val f = if (s0 == s1) 0.0 else ((s0 - def.from) / (s0 - s1)).coerceIn(0.0, 1.0)
        val startT = curve.time(i) + f * curve.step
        val stopT = curve.time(stop)
        return Metric(def.id, stopT - startT, def.from, curve.distAt(stopT) - curve.distAt(startT))
    }

    private fun stillAltitude(fixes: List<Fix>, launch: Double): Double? {
        val before = fixes.filter { it.t <= launch && it.altitude != null }.takeLast(5)
        return if (before.isEmpty()) null else before.mapNotNull { it.altitude }.average()
    }

    internal fun summarize(
        curve: Dense,
        t0: Double,
        launch: Double,
        rollout: Boolean,
        metrics: List<Metric>,
        runFixes: List<Fix>,
        accel: List<Accel>,
    ): RunResult {
        var peak = 0.0
        for (v in curve.speed) peak = max(peak, v)
        // Hardest pull over a quarter second.
        val w = (0.25 / curve.step).toInt()
        var peakA = 0.0
        for (i in w until curve.size) peakA = max(peakA, (curve.speed[i] - curve.speed[i - w]) / (w * curve.step))
        val duration = curve.end - t0
        val trace = ArrayList<TracePoint>()
        val traceStep = (0.1 / curve.step).toInt()
        val first = ((t0 - curve.t0) / curve.step).toInt().coerceAtLeast(0)
        val d0 = curve.distAt(t0)
        var i = first
        while (i < curve.size) {
            trace += TracePoint(curve.time(i) - t0, curve.speed[i], curve.dist[i] - d0)
            i += traceStep
        }
        val span = runFixes.lastOrNull()?.let { it.t - launch } ?: 0.0
        val hz = if (span > 0.5) (runFixes.size - 1).coerceAtLeast(0) / span else 0.0
        val sa = runFixes.mapNotNull { it.speedAccuracy }.takeIf { it.isNotEmpty() }?.average()
        val ha = runFixes.mapNotNull { it.accuracy }.takeIf { it.isNotEmpty() }?.average()
        return RunResult(
            launchT = launch,
            rollout = rollout,
            metrics = metrics,
            peakSpeed = peak,
            peakG = peakA / G,
            gradePercent = grade(runFixes, curve, t0),
            gpsHz = hz,
            speedAccuracy = sa,
            accuracy = ha,
            accelUsed = curve.accelUsed,
            trace = trace,
            duration = duration,
            distance = curve.dist[curve.size - 1] - d0,
        )
    }

    /** Height change over the first quarter mile (or the whole run if shorter), as a grade. */
    private fun grade(fixes: List<Fix>, curve: Dense, t0: Double): Double? {
        val withAlt = fixes.filter { it.altitude != null }
        if (withAlt.size < 3) return null
        val endT = curve.distanceAt(MILE / 4) ?: curve.end
        val first = withAlt.take(3).mapNotNull { it.altitude }.average()
        val near = withAlt.filter { it.t <= endT }.takeLast(3)
        if (near.size < 2) return null
        val last = near.mapNotNull { it.altitude }.average()
        val d = curve.distAt(endT) - curve.distAt(t0)
        if (d < 50) return null
        return (last - first) / d * 100
    }
}
