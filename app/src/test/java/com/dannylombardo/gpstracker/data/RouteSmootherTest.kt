package com.dannylombardo.gpstracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class RouteSmootherTest {

    private val metersPerDegreeLat = 6_371_000.0 * PI / 180
    private val metersPerDegreeLon = metersPerDegreeLat * cos(45.0 * PI / 180)

    private fun point(eastMeters: Double, northMeters: Double, seconds: Long, speed: Float? = 14f, accuracy: Float? = 5f) =
        RoutePoint(
            tripId = 1,
            time = seconds * 1000,
            latitude = 45.0 + northMeters / metersPerDegreeLat,
            longitude = -75.0 + eastMeters / metersPerDegreeLon,
            accuracyMeters = accuracy,
            speedMetersPerSecond = speed,
        )

    private fun east(p: RoutePoint) = (p.longitude + 75.0) * metersPerDegreeLon
    private fun north(p: RoutePoint) = (p.latitude - 45.0) * metersPerDegreeLat

    /** A loop of a roundabout, radius 30 m, with a fix every 5 s at ~14 m/s (only ~5 fixes around). */
    private fun roundabout(): List<RoutePoint> = (0..5).map { i ->
        val angle = i * 70.0 * PI / 180
        point(30 * cos(angle), 30 * sin(angle), i * 5L)
    }

    /** Sharpest turn along the line, in degrees (0 = straight on). */
    private fun sharpestTurn(points: List<RoutePoint>): Double = (1 until points.lastIndex).maxOf { i ->
        val ax = east(points[i]) - east(points[i - 1]); val ay = north(points[i]) - north(points[i - 1])
        val bx = east(points[i + 1]) - east(points[i]); val by = north(points[i + 1]) - north(points[i])
        val cos = (ax * bx + ay * by) / (hypot(ax, ay) * hypot(bx, by))
        acos(cos.coerceIn(-1.0, 1.0)) * 180 / PI
    }

    @Test
    fun `rounds off a curve drawn from sparse fixes`() {
        val raw = roundabout()
        val smooth = RouteSmoother.smooth(raw)

        assertTrue(smooth.size > raw.size * 3)
        assertTrue("raw turns ${sharpestTurn(raw)}", sharpestTurn(raw) >= 69.0)
        assertTrue("smoothed turns ${sharpestTurn(smooth)}", sharpestTurn(smooth) < 25.0)
        // Stays on the circle rather than cutting across or bulging out.
        for (p in smooth) assertEquals(30.0, hypot(east(p), north(p)), 6.0)
    }

    @Test
    fun `still passes through every fix and keeps time order`() {
        val raw = roundabout()
        val smooth = RouteSmoother.smooth(raw)
        for (fix in raw) assertTrue(fix in smooth)
        assertEquals(raw.first(), smooth.first())
        assertEquals(raw.last(), smooth.last())
        assertEquals(smooth.map { it.time }, smooth.map { it.time }.sorted())
    }

    @Test
    fun `added points blend time and speed of the fixes either side`() {
        val raw = listOf(
            point(0.0, 0.0, 0, speed = 10f),
            point(50.0, 0.0, 5, speed = 10f),
            point(150.0, 0.0, 10, speed = 30f),
            point(250.0, 0.0, 15, speed = 30f),
        )
        val smooth = RouteSmoother.smooth(raw)
        val between = smooth.filter { it.time in 5_001 until 10_000 }
        assertTrue(between.isNotEmpty())
        for (p in between) {
            val f = (p.time - 5_000) / 5_000.0
            assertEquals(10 + 20 * f, p.speedMetersPerSecond!!.toDouble(), 0.01)
            // On a straight road the curve stays straight.
            assertEquals(0.0, north(p), 0.5)
        }
    }

    @Test
    fun `drops a lone spike gps threw far off the road`() {
        val raw = listOf(
            point(0.0, 0.0, 0),
            point(70.0, 0.0, 5),
            point(140.0, 400.0, 10, accuracy = 20f), // 400 m off and back in 5 s
            point(210.0, 0.0, 15),
            point(280.0, 0.0, 20),
        )
        val clean = RouteSmoother.dropOutliers(raw)
        assertEquals(4, clean.size)
        assertFalse(raw[2] in clean)
    }

    @Test
    fun `keeps a real u-turn`() {
        val raw = listOf(
            point(0.0, 0.0, 0, speed = 8f),
            point(40.0, 0.0, 5, speed = 6f),
            point(50.0, 10.0, 8, speed = 4f),
            point(40.0, 20.0, 11, speed = 6f),
            point(0.0, 20.0, 16, speed = 8f),
        )
        assertEquals(raw, RouteSmoother.dropOutliers(raw))
    }

    @Test
    fun `drops unsure fixes when there are enough good ones`() {
        val raw = listOf(
            point(0.0, 0.0, 0),
            point(70.0, 0.0, 5),
            point(140.0, 30.0, 10, accuracy = 120f),
            point(210.0, 0.0, 15),
        )
        assertFalse(raw[2] in RouteSmoother.dropOutliers(raw))
    }

    @Test
    fun `leaves a stop or a signal gap straight`() {
        val raw = listOf(
            point(0.0, 0.0, 0),
            point(70.0, 0.0, 5),
            point(80.0, 0.0, 65), // a minute at the lights
            point(150.0, 0.0, 70),
            point(1_500.0, 300.0, 140), // tunnel: no signal for over a kilometre
            point(1_570.0, 300.0, 145),
        )
        val smooth = RouteSmoother.smooth(raw)
        assertTrue(smooth.none { it.time in 5_001 until 65_000 })
        assertTrue(smooth.none { it.time in 70_001 until 140_000 })
    }

    @Test
    fun `short routes are passed through`() {
        val two = listOf(point(0.0, 0.0, 0), point(70.0, 0.0, 5))
        assertEquals(two, RouteSmoother.smooth(two))
        assertTrue(RouteSmoother.smooth(emptyList()).isEmpty())
    }

    @Test
    fun `speed colours still split cleanly on the smoothed line`() {
        val raw = listOf(
            point(0.0, 0.0, 0, speed = 8f),
            point(40.0, 0.0, 5, speed = 8f),
            point(140.0, 0.0, 10, speed = 20f),
            point(240.0, 0.0, 15, speed = 20f),
        )
        val runs = SpeedRuns.of(RouteSmoother.smooth(raw))
        assertEquals(listOf(SpeedBand.SLOW, SpeedBand.FAST), runs.map { it.band })
        assertEquals(runs[0].points.last(), runs[1].points.first())
        assertTrue(abs(runs.last().points.last().time - 15_000) == 0L)
    }
}
