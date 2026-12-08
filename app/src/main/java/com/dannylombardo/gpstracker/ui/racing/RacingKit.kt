package com.dannylombardo.gpstracker.ui.racing

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.racing.GpsStatus
import com.dannylombardo.gpstracker.racing.KMH
import com.dannylombardo.gpstracker.racing.MPH
import com.dannylombardo.gpstracker.racing.TracePoint
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

/** "4.32 s" */
internal fun formatRunSeconds(s: Double): String = String.format(Locale.getDefault(), "%.2f s", s)

/** "1:23.45", or "43.21" under a minute. */
internal fun formatLap(s: Double): String {
    val total = max(0.0, s)
    val m = (total / 60).toInt()
    val rest = total - m * 60
    return if (m > 0) String.format(Locale.getDefault(), "%d:%05.2f", m, rest) else String.format(Locale.getDefault(), "%.2f", rest)
}

/** "+0.42" or "−0.42". */
internal fun formatDelta(s: Double): String = (if (s < 0) "−" else "+") + String.format(Locale.getDefault(), "%.2f", abs(s))

internal fun speedValue(mps: Double, mph: Boolean): Double = if (mph) mps / MPH else mps / KMH
internal fun speedUnit(mph: Boolean) = if (mph) "mph" else "km/h"
internal fun formatSpeedIn(mps: Double, mph: Boolean): String = "${speedValue(mps, mph).toInt()} ${speedUnit(mph)}"

/** Seconds on the fix clock, ticking every frame, for running timers. */
@Composable
internal fun rememberFixClock(): State<Double> = produceState(SystemClock.elapsedRealtimeNanos() / 1e9) {
    while (true) withFrameNanos { value = SystemClock.elapsedRealtimeNanos() / 1e9 }
}

internal fun gpsGradeLabel(grade: Int) = when (grade) {
    3 -> "Excellent"
    2 -> "Good"
    1 -> "Weak"
    else -> "No fix"
}

internal fun gpsGradeColor(grade: Int) = when (grade) {
    3 -> Color(0xFF34C759)
    2 -> Color(0xFF8BC34A)
    1 -> Color(0xFFFFB300)
    else -> Color(0xFFFF453A)
}

/** "GPS 10 Hz · 18 sats · ±2.1 m" with a coloured dot. */
@Composable
internal fun GpsQualityChip(gps: GpsStatus, text: Color, background: Color, modifier: Modifier = Modifier) {
    Row(
        modifier.background(background, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(gpsGradeColor(gps.grade), CircleShape))
        Spacer(Modifier.width(6.dp))
        val parts = buildList {
            add(if (gps.hasFix) "GPS ${String.format(Locale.getDefault(), "%.0f", gps.hz)} Hz" else "Finding GPS")
            if (gps.satellitesUsed > 0) add("${gps.satellitesUsed} sats")
            if (gps.hasFix) gps.accuracy?.let { add(String.format(Locale.getDefault(), "±%.1f m", it)) }
        }
        Text(parts.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = text)
    }
}

/**
 * Speed against time for a run, with dashed lines at a few key speeds so you can see
 * where 60 mph and 100 km/h fell.
 */
@Composable
internal fun RunChart(
    trace: List<TracePoint>,
    color: Color,
    grid: Color,
    mph: Boolean,
    modifier: Modifier = Modifier,
) {
    if (trace.size < 2) return
    Canvas(modifier) {
        val maxT = trace.last().t.coerceAtLeast(1.0)
        val top = speedValue(trace.maxOf { it.speed }, mph)
        val step = if (top > 150) 50.0 else if (top > 60) 20.0 else 10.0
        val maxV = ceil(top / step).coerceAtLeast(1.0) * step
        fun x(t: Double) = (t / maxT * size.width).toFloat()
        fun y(v: Double) = (size.height - v / maxV * size.height).toFloat()
        var g = step
        while (g < maxV) {
            drawLine(grid, Offset(0f, y(g)), Offset(size.width, y(g)), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)))
            g += step
        }
        val path = Path()
        trace.forEachIndexed { i, p ->
            val px = x(p.t)
            val py = y(speedValue(p.speed, mph))
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        val fill = Path().apply {
            addPath(path)
            lineTo(x(trace.last().t), size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(fill, color.copy(alpha = 0.14f))
        drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
