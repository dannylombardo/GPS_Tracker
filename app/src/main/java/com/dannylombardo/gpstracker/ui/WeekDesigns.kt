package com.dannylombardo.gpstracker.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.WeeklySummary
import com.dannylombardo.gpstracker.ui.theme.BarDesign
import com.dannylombardo.gpstracker.ui.theme.HeroColors
import com.dannylombardo.gpstracker.ui.theme.WeekDesign
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.tabular
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle as DayStyle
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/*
 * The other designs for the This week card (the original is WeekCard in DrivesScreen.kt).
 * Every design shows the same things and works the same way: the week's dates with
 * previous/next arrows, the kilometres (counting up like the original), a mark per day
 * that opens that day when tapped, the six figures, the split between cars and the
 * note about drives by someone else.
 */

/** One of the week's six figures. */
private class WeekFigure(val label: String, val value: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private fun figures(week: WeeklySummary) = listOf(
    WeekFigure("Drives", week.driveCount.toString(), Icons.Rounded.DirectionsCar),
    WeekFigure("Time", formatDuration(week.drivingMillis, zero = "0 min"), Icons.Rounded.Schedule),
    WeekFigure("Avg speed", formatSpeed(week.averageSpeedMetersPerSecond), Icons.Rounded.Speed),
    WeekFigure("Top speed", formatSpeed(week.topSpeedMetersPerSecond), Icons.Rounded.Timer),
    WeekFigure("Spent on fuel", formatMoney(week.moneySpent), Icons.Rounded.Payments),
    WeekFigure("Litres", formatLitres(week.litresBought), Icons.Rounded.WaterDrop),
)

private val dayLetters: List<String>
    get() = DayOfWeek.entries.map { it.getDisplayName(DayStyle.NARROW, Locale.getDefault()) }

@Composable
internal fun AltWeekCard(
    design: WeekDesign,
    week: WeeklySummary,
    isCurrentWeek: Boolean,
    carSplit: List<Pair<Car, Double>>?,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onDayClick: (Int) -> Unit,
) {
    val todayIndex = if (isCurrentWeek) LocalDate.now().dayOfWeek.value - 1 else null
    when (design) {
        WeekDesign.Rings -> RingsWeek(week, isCurrentWeek, todayIndex, carSplit, onPrevious, onNext, onDayClick)
        WeekDesign.Line -> LineWeek(week, isCurrentWeek, todayIndex, carSplit, onPrevious, onNext, onDayClick)
        WeekDesign.Odometer -> OdometerWeek(week, isCurrentWeek, todayIndex, carSplit, onPrevious, onNext, onDayClick)
        WeekDesign.Bento -> BentoWeek(week, isCurrentWeek, todayIndex, carSplit, onPrevious, onNext, onDayClick)
        WeekDesign.Minimal, WeekDesign.Classic -> MinimalWeek(week, isCurrentWeek, todayIndex, carSplit, onPrevious, onNext, onDayClick)
    }
}

/** "This week" and its dates, with the previous and next arrows. */
@Composable
private fun WeekHeader(
    week: WeeklySummary,
    isCurrentWeek: Boolean,
    color: Color,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onHero: Boolean = true,
    title: String? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                title ?: if (isCurrentWeek) "This week" else "Week of ${formatShortDate(week.weekStart)}",
                style = MaterialTheme.typography.titleMedium,
                color = color,
            )
            Text(
                "${formatShortDate(week.weekStart)} – ${formatShortDate(week.weekEnd)}",
                style = MaterialTheme.typography.bodySmall,
                color = color.copy(alpha = 0.75f),
            )
        }
        if (onHero) {
            HeroArrow(Icons.Rounded.ChevronLeft, "Previous week", enabled = true, onClick = onPrevious)
            Spacer(Modifier.width(8.dp))
            HeroArrow(Icons.Rounded.ChevronRight, "Next week", enabled = !isCurrentWeek, onClick = onNext)
        } else {
            GlassIconButton(Icons.Rounded.ChevronLeft, "Previous week", onClick = onPrevious, size = 36.dp)
            Spacer(Modifier.width(8.dp))
            GlassIconButton(Icons.Rounded.ChevronRight, "Next week", onClick = onNext, enabled = !isCurrentWeek, size = 36.dp)
        }
    }
}

@Composable
private fun SixStats(week: WeeklySummary, color: Color) {
    val all = figures(week)
    all.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { HeroStat(it.label, it.value, color, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun WeekFooter(week: WeeklySummary, carSplit: List<Pair<Car, Double>>?, color: Color) {
    if (carSplit != null) CarSplit(carSplit, color)
    if (week.otherDriverCount > 0) {
        Text(
            "${week.otherDriverCount} driven by someone else, not counted",
            style = MaterialTheme.typography.bodySmall,
            color = color.copy(alpha = 0.75f),
        )
    }
}

/** The days as slices of a ring around the total, like a fitness app's activity ring. */
@Composable
private fun RingsWeek(
    week: WeeklySummary,
    isCurrentWeek: Boolean,
    todayIndex: Int?,
    carSplit: List<Pair<Car, Double>>?,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onDayClick: (Int) -> Unit,
) {
    val onHero = HeroColors.content
    HeroCard(HeroColors.drive, watermark = Icons.Rounded.DirectionsCar) {
        WeekHeader(week, isCurrentWeek, onHero, onPrevious, onNext)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(176.dp), contentAlignment = Alignment.Center) {
                DayRing(week.dailyDistanceMeters, todayIndex, onHero, onDayClick, Modifier.size(176.dp))
                // Number and unit stacked, and the number shrinks as it grows, so it always fits inside the ring.
                val km = countUpKm(week.distanceMeters)
                val number = String.format(Locale.getDefault(), "%.1f", km)
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(104.dp)) {
                    FitText(number, MaterialTheme.typography.headlineLarge.tabular(), onHero)
                    Text("km", style = MaterialTheme.typography.labelLarge, color = onHero.copy(alpha = 0.8f))
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                figures(week).forEach { f ->
                    Column {
                        Text(f.value, style = MaterialTheme.typography.titleSmall.tabular(), color = onHero, maxLines = 1)
                        Text(f.label, style = MaterialTheme.typography.labelSmall, color = onHero.copy(alpha = 0.75f), maxLines = 1)
                    }
                }
            }
        }
        WeekFooter(week, carSplit, onHero)
    }
}

@Composable
private fun DayRing(daily: List<Double>, todayIndex: Int?, color: Color, onDayClick: (Int) -> Unit, modifier: Modifier) {
    val max = daily.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    val growth = remember { Animatable(0f) }
    LaunchedEffect(daily) {
        growth.snapTo(0f)
        growth.animateTo(1f, tween(800, easing = FastOutSlowInEasing))
    }
    val measurer = rememberTextMeasurer()
    val letters = dayLetters
    val labelStyle = MaterialTheme.typography.labelSmall
    Canvas(
        modifier.pointerInput(Unit) {
            detectTapGestures { p ->
                val cx = size.width / 2f
                val cy = size.height / 2f
                if (hypot(p.x - cx, p.y - cy) < size.width * 0.25f) return@detectTapGestures
                val angle = (Math.toDegrees(atan2((p.y - cy).toDouble(), (p.x - cx).toDouble())) + 90 + 360) % 360
                onDayClick((angle / (360.0 / 7)).toInt().coerceIn(0, 6))
            }
        },
    ) {
        val stroke = 14.dp.toPx()
        // Room outside the ring for the day letters, so they never touch it.
        val inset = stroke / 2 + 18.dp.toPx()
        val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
        val slice = 360f / 7
        val gap = 5f
        daily.forEachIndexed { i, meters ->
            val start = -90f + i * slice + gap / 2
            val sweep = slice - gap
            drawArc(color.copy(alpha = 0.14f), start, sweep, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
            if (meters > 0) {
                val fill = (sweep * (meters / max).toFloat() * growth.value).coerceAtLeast(3f)
                drawArc(color, start, fill, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
            }
            // The day's letter just outside its slice.
            val mid = Math.toRadians((start + sweep / 2).toDouble())
            val r = size.width / 2 - 8.dp.toPx()
            val bold = i == todayIndex
            val layout = measurer.measure(
                letters[i],
                labelStyle.copy(color = color.copy(alpha = if (bold) 1f else 0.7f), fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal),
            )
            drawText(
                layout,
                topLeft = Offset(
                    (size.width / 2 + r * cos(mid)).toFloat() - layout.size.width / 2f,
                    (size.height / 2 + r * sin(mid)).toFloat() - layout.size.height / 2f,
                ),
            )
        }
    }
}

/** The total over a smooth line through the week's days, shaded underneath. */
@Composable
private fun LineWeek(
    week: WeeklySummary,
    isCurrentWeek: Boolean,
    todayIndex: Int?,
    carSplit: List<Pair<Car, Double>>?,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onDayClick: (Int) -> Unit,
) {
    val onHero = HeroColors.content
    HeroCard(HeroColors.drive, watermark = Icons.Rounded.DirectionsCar) {
        WeekHeader(week, isCurrentWeek, onHero, onPrevious, onNext)
        CountingKm(week.distanceMeters, color = onHero, once = "week")
        Column {
            TrendLine(week.dailyDistanceMeters, todayIndex, onHero, Modifier.fillMaxWidth().height(110.dp))
            Row(Modifier.fillMaxWidth()) {
                week.dailyDistanceMeters.forEachIndexed { i, meters ->
                    Column(
                        Modifier
                            .weight(1f)
                            .clickable(onClickLabel = "Open day") { onDayClick(i) }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            dayLetters[i],
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (i == todayIndex) FontWeight.Bold else FontWeight.Normal,
                            color = onHero.copy(alpha = if (i == todayIndex) 1f else 0.75f),
                        )
                        Text(
                            if (meters > 0) String.format(Locale.getDefault(), "%.0f", meters / 1000) else "–",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = onHero.copy(alpha = 0.6f),
                        )
                    }
                }
            }
        }
        SixStats(week, onHero)
        WeekFooter(week, carSplit, onHero)
    }
}

@Composable
private fun TrendLine(daily: List<Double>, todayIndex: Int?, color: Color, modifier: Modifier) {
    val max = daily.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    val growth = remember { Animatable(0f) }
    LaunchedEffect(daily) {
        growth.snapTo(0f)
        growth.animateTo(1f, tween(800, easing = FastOutSlowInEasing))
    }
    Canvas(modifier) {
        val step = size.width / daily.size
        val top = 10.dp.toPx()
        val bottom = size.height - 6.dp.toPx()
        val points = daily.mapIndexed { i, m ->
            Offset(step * (i + 0.5f), bottom - (bottom - top) * (m / max).toFloat() * growth.value)
        }
        val line = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 1 until points.size) {
                val a = points[i - 1]
                val b = points[i]
                val midX = (a.x + b.x) / 2
                cubicTo(midX, a.y, midX, b.y, b.x, b.y)
            }
        }
        val fill = Path().apply {
            addPath(line)
            lineTo(points.last().x, size.height)
            lineTo(points.first().x, size.height)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.32f), color.copy(alpha = 0f))))
        drawPath(line, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        points.forEachIndexed { i, p ->
            val today = i == todayIndex
            drawCircle(color, radius = (if (today) 6 else 4).dp.toPx(), center = p)
            if (today) drawCircle(color.copy(alpha = 0.3f), radius = 11.dp.toPx(), center = p)
        }
    }
}

/** A car dashboard: rolling odometer digits on graphite, LED day meters and a gauge cluster of figures. */
@Composable
private fun OdometerWeek(
    week: WeeklySummary,
    isCurrentWeek: Boolean,
    todayIndex: Int?,
    carSplit: List<Pair<Car, Double>>?,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onDayClick: (Int) -> Unit,
) {
    val onHero = HeroColors.content
    val led = Color(0xFF7CFFB2)
    val accent = MaterialTheme.apple.racing
    HeroCard(HeroColors.carbon) {
        WeekHeader(
            week,
            isCurrentWeek,
            onHero,
            onPrevious,
            onNext,
            title = if (isCurrentWeek) "TRIP · THIS WEEK" else "TRIP · WEEK OF ${formatShortDate(week.weekStart).uppercase()}",
        )
        OdometerDigits(week.distanceMeters, accent)
        WeekBars(
            dailyMeters = week.dailyDistanceMeters,
            todayIndex = todayIndex,
            barColor = led,
            trackColor = onHero.copy(alpha = 0.07f),
            labelColor = onHero.copy(alpha = 0.7f),
            onDayClick = onDayClick,
            design = BarDesign.Blocks,
        )
        figures(week).chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { f ->
                    Column(
                        Modifier
                            .weight(1f)
                            .border(1.dp, onHero.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Text(
                            f.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                            color = led.copy(alpha = 0.8f),
                            maxLines = 1,
                        )
                        Text(
                            f.value,
                            style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                            color = onHero,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        WeekFooter(week, carSplit, onHero)
    }
}

/** Kilometres as odometer wheels, the tenths on a coloured wheel, rolling up like CountingKm. */
@Composable
private fun OdometerDigits(meters: Double, tenthsColor: Color) {
    val km = countUpKm(meters)
    val text = String.format(Locale.US, "%06.1f", km.coerceAtMost(99999.9f)).replace(".", "")
    // Digit size follows the width available, so the wheels never run off the card
    // (side rail, big spacing or huge text all leave less room).
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val digitSp = with(density) {
        val room = maxWidth - 40.dp - 6 * 17.dp
        (room / (6 * 0.62f)).coerceIn(12.dp, 32.dp).toSp()
    }
    Row(verticalAlignment = Alignment.Bottom) {
        text.forEachIndexed { i, ch ->
            val tenths = i == text.lastIndex
            Box(
                Modifier
                    .padding(end = 3.dp)
                    .background(
                        Brush.verticalGradient(
                            if (tenths) listOf(tenthsColor.copy(alpha = 0.7f), tenthsColor, tenthsColor.copy(alpha = 0.7f))
                            else listOf(Color(0xFF2A2A2E), Color(0xFF0C0C0E), Color(0xFF2A2A2E)),
                        ),
                        RoundedCornerShape(4.dp),
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 7.dp, vertical = 4.dp),
            ) {
                Text(
                    ch.toString(),
                    style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = digitSp, fontWeight = FontWeight.Bold),
                    color = Color.White,
                )
            }
        }
        Text(
            "km",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White.copy(alpha = 0.75f),
            modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
        )
    }
}
}

/** The total on its own coloured tile, then a tile for each figure. */
@Composable
private fun BentoWeek(
    week: WeeklySummary,
    isCurrentWeek: Boolean,
    todayIndex: Int?,
    carSplit: List<Pair<Car, Double>>?,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onDayClick: (Int) -> Unit,
) {
    val onHero = HeroColors.content
    val apple = MaterialTheme.apple
    val accents = listOf(apple.blue, apple.indigo, apple.teal, apple.red, apple.green, apple.amber)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HeroCard(HeroColors.drive, watermark = Icons.Rounded.DirectionsCar) {
            WeekHeader(week, isCurrentWeek, onHero, onPrevious, onNext)
            Row(verticalAlignment = Alignment.Bottom) {
                CountingKm(week.distanceMeters, color = onHero, style = MaterialTheme.typography.displayMedium, once = "week")
            }
            WeekBars(
                dailyMeters = week.dailyDistanceMeters,
                todayIndex = todayIndex,
                barColor = onHero,
                trackColor = onHero.copy(alpha = 0.12f),
                labelColor = onHero.copy(alpha = 0.75f),
                onDayClick = onDayClick,
                modifier = Modifier.height(92.dp),
            )
            WeekFooter(week, carSplit, onHero)
        }
        figures(week).chunked(2).forEachIndexed { r, row ->
            StatRow {
                row.forEachIndexed { c, f ->
                    StatTile(f.icon, f.label, f.value, Modifier.weight(1f), accents[r * 2 + c])
                }
            }
        }
    }
}

/** No card at all: a big number in the theme colour, quiet bars and plain figures. */
@Composable
private fun MinimalWeek(
    week: WeeklySummary,
    isCurrentWeek: Boolean,
    todayIndex: Int?,
    carSplit: List<Pair<Car, Double>>?,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onDayClick: (Int) -> Unit,
) {
    val text = MaterialTheme.colorScheme.onSurface
    val primary = MaterialTheme.colorScheme.primary
    Column(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        WeekHeader(week, isCurrentWeek, text, onPrevious, onNext, onHero = false)
        CountingKm(week.distanceMeters, color = primary, style = MaterialTheme.typography.displayLarge, once = "week")
        WeekBars(
            dailyMeters = week.dailyDistanceMeters,
            todayIndex = todayIndex,
            barColor = primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            onDayClick = onDayClick,
        )
        SixStats(week, text)
        WeekFooter(week, carSplit, text)
    }
}

/** One line of text that shrinks its font until it fits the width it's given, rather than spilling over. */
@Composable
internal fun FitText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val maxWidth = constraints.maxWidth
        val fitted = remember(text, style, maxWidth) {
            var size = style.fontSize
            var tries = 0
            while (tries < 12 && measurer.measure(text, style.copy(fontSize = size), maxLines = 1, softWrap = false).size.width > maxWidth) {
                size *= 0.9f
                tries++
            }
            style.copy(fontSize = size)
        }
        Text(text, style = fitted, color = color, maxLines = 1, softWrap = false)
    }
}

/** The week's kilometres counting up like CountingKm does (once per app launch, or not at all if turned off). */
@Composable
private fun countUpKm(meters: Double): Float {
    val enabled = LocalCountUp.current
    val target = (meters / 1000).toFloat()
    val shown = remember {
        val intro = enabled && "week" !in CountUpOnce.played
        Animatable(if (intro) 0f else target)
    }
    LaunchedEffect(target, enabled) {
        if (!enabled) {
            shown.snapTo(target)
            return@LaunchedEffect
        }
        if (target > 0f) CountUpOnce.played += "week"
        shown.animateTo(target, tween(durationMillis = 900, easing = FastOutSlowInEasing))
    }
    return shown.value
}

/** Used by the Theme & layout page to preview the week designs with made-up numbers. */
internal fun sampleWeek(): WeeklySummary {
    val start = WeeklySummary.weekStartOf(LocalDate.now())
    return WeeklySummary(
        weekStart = start,
        trips = emptyList(),
        distanceMeters = 248_600.0,
        driveCount = 12,
        drivingMillis = (4 * 60 + 32) * 60_000L,
        topSpeedMetersPerSecond = 128 / 3.6,
        dailyDistanceMeters = listOf(42_000.0, 31_500.0, 18_200.0, 55_900.0, 27_000.0, 61_000.0, 13_000.0),
        otherDriverCount = 0,
        unansweredCount = 0,
    )
}
