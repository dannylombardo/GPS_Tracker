package com.dannylombardo.gpstracker.data

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Turns a drive's raw GPS fixes into a line that looks like the road that was driven,
 * entirely on the phone.
 *
 * GPS reports a fix every few seconds, so at 50 km/h the fixes are ~70 m apart and a
 * curve or a roundabout drawn fix to fix comes out as a few sharp corners. Here:
 *
 * 1. Fixes GPS was unsure of, and lone fixes that jump away and straight back (a
 *    "spike" no car could drive), are dropped.
 * 2. The gaps between fixes are filled with a centripetal Catmull-Rom curve through
 *    the fixes. The curve still passes through every kept fix; the centripetal kind
 *    doesn't loop or overshoot at tight turns the way a plain spline can.
 *
 * Every added point gets a time, speed and accuracy blended from the two fixes it sits
 * between, so the speed colours and the slider marker work on the smoothed line just as
 * on the raw one. Long stops and signal gaps (tunnels) are left straight.
 */
object RouteSmoother {
    /** Fixes less sure than this are left out, as long as enough better ones remain. */
    private const val MAX_ACCURACY_METERS = 50f

    /** Aim for one drawn point about this often along the curve. */
    private const val STEP_METERS = 6.0

    /** At most this many pieces between two fixes. */
    private const val MAX_PIECES = 16

    /** Gaps longer than this in time are a stop or lost signal and stay straight, like the speed colours treat them. */
    private const val GAP_MILLIS = 20_000L

    /** Gaps longer than this in distance (lost signal) stay straight rather than guessing a curve. */
    private const val MAX_CURVE_METERS = 400.0

    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun smooth(points: List<RoutePoint>): List<RoutePoint> {
        val clean = dropOutliers(points)
        if (clean.size < 3) return clean
        return interpolate(clean)
    }

    /** Sorted by time, one fix per moment, without unsure fixes and lone spikes. */
    internal fun dropOutliers(points: List<RoutePoint>): List<RoutePoint> {
        val sorted = points.sortedBy { it.time }.distinctBy { it.time }
        val sure = sorted.filter { (it.accuracyMeters ?: 0f) <= MAX_ACCURACY_METERS }
        var kept = if (sure.size >= 2 && sure.size >= sorted.size / 2) sure else sorted

        // A couple of passes, so two spikes in a row both go.
        repeat(2) {
            if (kept.size < 3) return kept
            val out = ArrayList<RoutePoint>(kept.size)
            out += kept.first()
            for (i in 1 until kept.lastIndex) {
                if (!isSpike(out.last(), kept[i], kept[i + 1])) out += kept[i]
            }
            out += kept.last()
            kept = out
        }
        return kept
    }

    /**
     * Whether [b] is a jump away and back no car could have driven: getting to it from
     * [a] and on to [c] would take far more speed than the car was doing, while [a] to
     * [c] directly is a believable drive.
     */
    private fun isSpike(a: RoutePoint, b: RoutePoint, c: RoutePoint): Boolean {
        val ab = meters(a, b)
        val bc = meters(b, c)
        val ac = meters(a, c)
        val tab = (b.time - a.time) / 1000.0
        val tbc = (c.time - b.time) / 1000.0
        val tac = (c.time - a.time) / 1000.0
        if (tab <= 0 || tbc <= 0 || tac <= 0) return false
        val direct = ac / tac
        val reported = listOfNotNull(a.speedMetersPerSecond, b.speedMetersPerSecond, c.speedMetersPerSecond)
            .maxOrNull()?.toDouble() ?: direct
        val limit = max(reported, direct) * 2 + 10.0
        val noise = (b.accuracyMeters ?: 10f).toDouble()
        // The detour has to be well beyond GPS wobble too, so tight bends and U-turns stay.
        val detour = ab + bc - ac
        return ab / tab > limit && bc / tbc > limit && detour > 4 * noise + 40
    }

    private fun interpolate(points: List<RoutePoint>): List<RoutePoint> {
        val lat0 = points.first().latitude
        val lon0 = points.first().longitude
        val metersPerDegLat = EARTH_RADIUS_METERS * PI / 180
        val metersPerDegLon = metersPerDegLat * cos(lat0 * PI / 180)
        val xs = DoubleArray(points.size) { (points[it].longitude - lon0) * metersPerDegLon }
        val ys = DoubleArray(points.size) { (points[it].latitude - lat0) * metersPerDegLat }

        fun straight(i: Int): Boolean {
            if (i < 0 || i >= points.lastIndex) return true
            val length = hypot(xs[i + 1] - xs[i], ys[i + 1] - ys[i])
            return points[i + 1].time - points[i].time > GAP_MILLIS || length > MAX_CURVE_METERS
        }

        val out = ArrayList<RoutePoint>(points.size * 4)
        out += points.first()
        for (i in 0 until points.lastIndex) {
            val a = points[i]
            val b = points[i + 1]
            val length = hypot(xs[i + 1] - xs[i], ys[i + 1] - ys[i])
            val pieces = min(MAX_PIECES, ceil(length / STEP_METERS).toInt())
            if (straight(i) || pieces < 2) {
                out += b
                continue
            }
            // Control points either side; across a stop, a gap or the route's ends, a
            // mirrored point keeps the curve from bending toward something unrelated.
            val p1x = xs[i]; val p1y = ys[i]
            val p2x = xs[i + 1]; val p2y = ys[i + 1]
            val (p0x, p0y) = if (straight(i - 1)) (2 * p1x - p2x) to (2 * p1y - p2y) else xs[i - 1] to ys[i - 1]
            val (p3x, p3y) = if (straight(i + 1)) (2 * p2x - p1x) to (2 * p2y - p1y) else xs[i + 2] to ys[i + 2]

            val t0 = 0.0
            val t1 = t0 + knot(p0x, p0y, p1x, p1y)
            val t2 = t1 + knot(p1x, p1y, p2x, p2y)
            val t3 = t2 + knot(p2x, p2y, p3x, p3y)
            if (t1 == t0 || t2 == t1 || t3 == t2) {
                out += b
                continue
            }
            for (k in 1 until pieces) {
                val f = k.toDouble() / pieces
                val t = t1 + (t2 - t1) * f
                val x = catmullRom(p0x, p1x, p2x, p3x, t0, t1, t2, t3, t)
                val y = catmullRom(p0y, p1y, p2y, p3y, t0, t1, t2, t3, t)
                out += RoutePoint(
                    tripId = a.tripId,
                    time = a.time + ((b.time - a.time) * f).toLong(),
                    latitude = lat0 + y / metersPerDegLat,
                    longitude = lon0 + x / metersPerDegLon,
                    accuracyMeters = blend(a.accuracyMeters, b.accuracyMeters, f),
                    speedMetersPerSecond = blend(a.speedMetersPerSecond, b.speedMetersPerSecond, f),
                )
            }
            out += b
        }
        return out
    }

    /** Centripetal spacing: the square root of the distance between control points. */
    private fun knot(ax: Double, ay: Double, bx: Double, by: Double): Double =
        hypot(bx - ax, by - ay).pow(0.5)

    /** One coordinate of the Catmull-Rom curve at [t], between knots [t1] and [t2] (Barry-Goldman form). */
    private fun catmullRom(
        p0: Double, p1: Double, p2: Double, p3: Double,
        t0: Double, t1: Double, t2: Double, t3: Double,
        t: Double,
    ): Double {
        val a1 = (t1 - t) / (t1 - t0) * p0 + (t - t0) / (t1 - t0) * p1
        val a2 = (t2 - t) / (t2 - t1) * p1 + (t - t1) / (t2 - t1) * p2
        val a3 = (t3 - t) / (t3 - t2) * p2 + (t - t2) / (t3 - t2) * p3
        val b1 = (t2 - t) / (t2 - t0) * a1 + (t - t0) / (t2 - t0) * a2
        val b2 = (t3 - t) / (t3 - t1) * a2 + (t - t1) / (t3 - t1) * a3
        return (t2 - t) / (t2 - t1) * b1 + (t - t1) / (t2 - t1) * b2
    }

    private fun blend(a: Float?, b: Float?, f: Double): Float? =
        if (a != null && b != null) (a + (b - a) * f).toFloat() else null

    private fun meters(a: RoutePoint, b: RoutePoint): Double {
        val dLat = (b.latitude - a.latitude) * PI / 180
        val dLon = (b.longitude - a.longitude) * PI / 180 * cos((a.latitude + b.latitude) / 2 * PI / 180)
        return sqrt(dLat * dLat + dLon * dLon) * EARTH_RADIUS_METERS
    }
}
