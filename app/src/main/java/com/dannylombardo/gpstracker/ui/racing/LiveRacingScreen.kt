package com.dannylombardo.gpstracker.ui.racing

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.racing.DragLive
import com.dannylombardo.gpstracker.racing.DragSession
import com.dannylombardo.gpstracker.racing.LapLive
import com.dannylombardo.gpstracker.racing.MetricKind
import com.dannylombardo.gpstracker.racing.Metrics
import com.dannylombardo.gpstracker.racing.RacingMode
import com.dannylombardo.gpstracker.racing.RacingState
import com.dannylombardo.gpstracker.racing.RollLive
import com.dannylombardo.gpstracker.racing.RunResult
import com.dannylombardo.gpstracker.ui.theme.tabular
import java.util.Locale
import kotlin.math.abs

private val Black = Color(0xFF07070A)
private val Red = Color(0xFFFF2A1F)
private val Green = Color(0xFF30D158)
private val Amber = Color(0xFFFFB300)
private val Purple = Color(0xFFBF5AF2)
private val Ink = Color(0xFFF4F4F6)
private val Muted = Color(0xFF8B8B93)
private val Tile = Color.White.copy(alpha = 0.06f)

/** The live timer, always dark: the performance meter, roll-ons, or the lap timer. */
@Composable
internal fun LiveRacingScreen(vm: RacingViewModel, onBack: () -> Unit) {
    val state by vm.live.collectAsStateWithLifecycle()
    val mph by vm.mph.collectAsStateWithLifecycle()
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Black)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Close (timing keeps running)", tint = Ink)
                }
                Spacer(Modifier.weight(1f))
                state?.let { GpsQualityChip(it.gps, Ink, Color.White.copy(alpha = 0.08f)) }
            }
            Spacer(Modifier.height(16.dp))

            val s = state
            if (s == null) {
                Spacer(Modifier.height(80.dp))
                Text("Session ended", style = MaterialTheme.typography.headlineSmall, color = Ink)
                Text("Your runs and laps are on the Racing tab.", color = Muted, modifier = Modifier.padding(top = 8.dp))
                return@Column
            }
            when (s.mode) {
                RacingMode.Drag -> s.drag?.let { DragPanel(s, it, mph) }
                RacingMode.RollOn -> s.roll?.let { RollPanel(s, it, mph) }
                RacingMode.Laps -> s.lap?.let { LapPanel(s, it, mph, onSetLine = vm::setStartLine, onAddSplit = vm::addSplit) }
            }
            Spacer(Modifier.height(20.dp))
            DarkButton("End session", Icons.Rounded.Stop, Red, onClick = vm::stop)
            Text(
                "Closed roads and tracks only. Glance, don't stare.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

// ---------- Performance meter ----------

private val dragTiles = listOf("0-60mph", "0-100kmh", "60ft", "1/8mi", "1/4mi", "1/2mi", "100-200kmh", "60-130mph", "0-200kmh", "100-0kmh")

@Composable
private fun ColumnScope.DragPanel(s: RacingState, d: DragLive, mph: Boolean) {
    val now by rememberFixClock()
    val (label, color) = when (d.phase) {
        DragSession.Phase.WaitingForGps -> "WAITING FOR GPS" to Amber
        DragSession.Phase.Stop -> "COME TO A STOP" to Amber
        DragSession.Phase.Ready -> "READY · LAUNCH WHEN YOU WANT" to Green
        DragSession.Phase.Running -> "TIMING" to Red
    }
    PhaseBanner(label, color)
    Spacer(Modifier.height(18.dp))

    val running = d.phase == DragSession.Phase.Running
    val launch = d.launchT
    val big = when {
        running && launch != null -> String.format(Locale.getDefault(), "%.2f", (now - launch).coerceAtLeast(0.0))
        else -> s.speed?.let { speedValue(it, mph).toInt().toString() } ?: "–"
    }
    Text(big, style = MaterialTheme.typography.displayLarge.copy(fontSize = 96.sp, fontWeight = FontWeight.Bold).tabular(), color = Ink)
    Text(
        if (running) "SECONDS · ${s.speed?.let { formatSpeedIn(it, mph).uppercase() } ?: ""}" else speedUnit(mph).uppercase(),
        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 3.sp),
        color = Muted,
    )
    Spacer(Modifier.height(16.dp))
    GMeter(s.g, s.peakG)
    Spacer(Modifier.height(16.dp))

    val shown: RunResult? = d.running ?: d.last
    if (!running && d.last != null) {
        Text("LAST RUN", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp), color = Muted, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
    }
    MetricGrid(dragTiles, shown, mph)
    if (d.runs > 0) {
        Text(
            "${d.runs} run${if (d.runs == 1) "" else "s"} saved this session",
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
    shown?.let { QualityLine(it) }
}

@Composable
private fun MetricGrid(ids: List<String>, result: RunResult?, mph: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ids.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { id ->
                    val def = Metrics.def(id) ?: return@forEach
                    val m = result?.metric(id)
                    val sub = when {
                        m == null -> null
                        def.kind == MetricKind.Distance -> m.speed?.let { "@ " + formatSpeedIn(it, mph) }
                        def.kind == MetricKind.Braking -> m.meters?.let { String.format(Locale.getDefault(), "%.1f m", it) }
                        else -> null
                    }
                    DarkTile(def.label, m?.let { String.format(Locale.getDefault(), "%.2f", it.seconds) } ?: "–", if (m != null) "s" else null, sub, Modifier.weight(1f), highlight = m != null)
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun QualityLine(r: RunResult) {
    val parts = buildList {
        add(String.format(Locale.getDefault(), "%.0f Hz GPS", r.gpsHz))
        r.speedAccuracy?.let { add(String.format(Locale.getDefault(), "±%.1f km/h", it * 3.6)) }
        if (r.accelUsed) add("accelerometer fused")
        r.gradePercent?.let { if (abs(it) >= 1) add(String.format(Locale.getDefault(), "%+.1f%% grade", it)) }
        if (r.rollout) add("1 ft rollout")
    }
    Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
}

/** A bar from −1 g (braking, left) to +1 g (pulling, right), with the session's peak. */
@Composable
private fun GMeter(g: Double, peak: Double) {
    val shown by animateFloatAsState(g.toFloat().coerceIn(-1f, 1f), label = "g")
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Text("BRAKE", style = MaterialTheme.typography.labelSmall, color = Muted)
            Spacer(Modifier.weight(1f))
            Text(String.format(Locale.getDefault(), "%.2f g", g), style = MaterialTheme.typography.labelLarge.tabular(), color = Ink)
            Spacer(Modifier.weight(1f))
            Text("PULL", style = MaterialTheme.typography.labelSmall, color = Muted)
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Tile)) {
            Row(Modifier.fillMaxSize()) {
                val left = if (shown < 0) -shown else 0f
                val right = if (shown > 0) shown else 0f
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    Row(Modifier.fillMaxSize()) {
                        if (left < 1f) Spacer(Modifier.weight(1f - left))
                        if (left > 0f) Box(Modifier.weight(left).fillMaxHeight().background(Amber))
                    }
                }
                Box(Modifier.width(2.dp).fillMaxHeight().background(Ink.copy(alpha = 0.6f)))
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    Row(Modifier.fillMaxSize()) {
                        if (right > 0f) Box(Modifier.weight(right).fillMaxHeight().background(Red))
                        if (right < 1f) Spacer(Modifier.weight(1f - right))
                    }
                }
            }
        }
        if (peak > 0.05) {
            Text(
                String.format(Locale.getDefault(), "Peak pull %.2f g", peak),
                style = MaterialTheme.typography.labelSmall,
                color = Muted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

// ---------- Roll-on ----------

@Composable
private fun ColumnScope.RollPanel(s: RacingState, r: RollLive, mph: Boolean) {
    val from = r.def.from
    val (label, color) = when {
        !s.gps.hasFix -> "WAITING FOR GPS" to Amber
        r.armed -> "ARMED · GO WHEN READY" to Green
        else -> "DROP BELOW ${formatSpeedIn(from, mph).uppercase()}" to Amber
    }
    PhaseBanner(label, color)
    Spacer(Modifier.height(18.dp))
    Text(r.def.label.uppercase(), style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 2.sp), color = Muted)
    Text(
        s.speed?.let { speedValue(it, mph).toInt().toString() } ?: "–",
        style = MaterialTheme.typography.displayLarge.copy(fontSize = 96.sp, fontWeight = FontWeight.Bold).tabular(),
        color = Ink,
    )
    Text(speedUnit(mph).uppercase(), style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 3.sp), color = Muted)
    Spacer(Modifier.height(16.dp))
    GMeter(s.g, s.peakG)
    Spacer(Modifier.height(16.dp))
    val last = r.last?.metric(r.def.id)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        DarkTile("Last ${r.def.label}", last?.let { String.format(Locale.getDefault(), "%.2f", it.seconds) } ?: "–", if (last != null) "s" else null, last?.meters?.let { String.format(Locale.getDefault(), "over %.0f m", it) }, Modifier.weight(1f), highlight = last != null)
        DarkTile("Runs", r.runs.toString(), null, "this session", Modifier.weight(1f))
    }
    r.last?.let { QualityLine(it) }
}

// ---------- Lap timer ----------

@Composable
private fun ColumnScope.LapPanel(s: RacingState, l: LapLive, mph: Boolean, onSetLine: () -> Unit, onAddSplit: () -> Unit) {
    val now by rememberFixClock()
    if (!l.lineSet) {
        PhaseBanner(if (s.gps.hasFix) "SET THE START/FINISH LINE" else "WAITING FOR GPS", if (s.gps.hasFix) Green else Amber)
        Spacer(Modifier.height(18.dp))
        Text(
            s.speed?.let { speedValue(it, mph).toInt().toString() } ?: "–",
            style = MaterialTheme.typography.displayLarge.copy(fontSize = 96.sp, fontWeight = FontWeight.Bold).tabular(),
            color = Ink,
        )
        Text(speedUnit(mph).uppercase(), style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 3.sp), color = Muted)
        Spacer(Modifier.height(20.dp))
        DarkButton("Set start/finish here", Icons.Rounded.Flag, Green, enabled = s.gps.grade > 0, onClick = onSetLine)
        Text(
            "Tap as you cross the line at speed, so it knows which way the track runs. You can also stop on the line and tap; the first time you cross it sets the direction.",
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp),
        )
        return
    }

    // When a lap finishes its time holds on screen for a few seconds, like a real lap timer.
    var seenLaps by remember { mutableIntStateOf(l.laps.size) }
    var holdUntil by remember { mutableDoubleStateOf(0.0) }
    if (l.laps.size != seenLaps) {
        seenLaps = l.laps.size
        holdUntil = now + 4.0
    }
    val holding = now < holdUntil && l.laps.isNotEmpty()
    val last = l.laps.lastOrNull()
    val lastIsBest = last != null && l.flash?.let { it.first == last.number && it.second } == true

    val start = l.lapStartT
    Text(l.trackName ?: "Track", style = MaterialTheme.typography.titleMedium, color = Ink)
    Spacer(Modifier.height(6.dp))
    PhaseBanner(
        when {
            holding && lastIsBest -> "LAP ${last!!.number} · BEST LAP"
            holding -> "LAP ${last!!.number}"
            start == null -> "OUT LAP · CROSS THE LINE TO START"
            else -> "LAP ${l.laps.size + 1}"
        },
        when {
            holding && lastIsBest -> Purple
            holding -> Ink
            start == null -> Amber
            else -> Red
        },
    )
    Spacer(Modifier.height(14.dp))
    val bigTime = when {
        holding -> formatLap(last!!.time)
        start != null -> formatLap(now - start)
        else -> "–:–"
    }
    Text(
        bigTime,
        style = MaterialTheme.typography.displayLarge.copy(fontSize = 80.sp, fontWeight = FontWeight.Bold).tabular(),
        color = if (holding && lastIsBest) Purple else Ink,
    )
    // Gap to the best lap, live.
    val shownDelta = if (holding && last != null && l.bestTime != null && !lastIsBest) last.time - l.bestTime else l.delta
    if (shownDelta != null && start != null) {
        val c by animateColorAsState(if (shownDelta <= 0) Green else Red, label = "delta")
        Text(
            formatDelta(shownDelta),
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold).tabular(),
            color = Color.White,
            modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(c).padding(horizontal = 18.dp, vertical = 4.dp),
        )
    }
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        DarkTile("Last", last?.let { formatLap(it.time) } ?: "–", null, last?.let { "top " + formatSpeedIn(it.topSpeed, mph) }, Modifier.weight(1f))
        DarkTile("Best", l.bestTime?.let { formatLap(it) } ?: "–", null, null, Modifier.weight(1f), valueColor = Purple)
        val predicted = if (l.bestTime != null && l.delta != null && start != null) l.bestTime + l.delta else null
        DarkTile("Predicted", predicted?.let { formatLap(it) } ?: "–", null, null, Modifier.weight(1f))
    }
    if (l.splits > 0) {
        Spacer(Modifier.height(10.dp))
        SectorRow(l)
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SmallDarkButton("Add split here", Icons.Rounded.AddLocationAlt, Modifier.weight(1f), onClick = onAddSplit)
        SmallDarkButton("Move line here", Icons.Rounded.Flag, Modifier.weight(1f), onClick = onSetLine)
    }
    if (l.laps.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        Text("LAPS", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp), color = Muted, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        val best = l.laps.minOf { it.time }
        l.laps.asReversed().forEach { lap ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${lap.number}", style = MaterialTheme.typography.bodyLarge.tabular(), color = Muted, modifier = Modifier.width(36.dp))
                Text(formatLap(lap.time), style = MaterialTheme.typography.titleMedium.tabular(), color = if (lap.time == best) Purple else Ink, modifier = Modifier.weight(1f))
                if (lap.sectors.isNotEmpty()) {
                    Text(
                        lap.sectors.joinToString("  ") { String.format(Locale.getDefault(), "%.2f", it) },
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = Muted,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                }
                Text(
                    if (lap.time == best) "best" else formatDelta(lap.time - best),
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = if (lap.time == best) Purple else Red,
                )
            }
        }
    }
}

/** This lap's sectors so far, purple for an all-time best sector, green within a tenth. */
@Composable
private fun SectorRow(l: LapLive) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        for (i in 0..l.splits) {
            val time = l.currentSectors.getOrNull(i)
            val best = l.bestSectors.getOrNull(i)
            val color = when {
                time == null -> Muted
                best == null || time <= best -> Purple
                time - best < 0.1 -> Green
                else -> Amber
            }
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Tile).padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text("S${i + 1}", style = MaterialTheme.typography.labelSmall, color = Muted)
                Text(time?.let { String.format(Locale.getDefault(), "%.2f", it) } ?: (best?.let { String.format(Locale.getDefault(), "%.2f", it) } ?: "–"), style = MaterialTheme.typography.titleMedium.tabular(), color = if (time == null) Muted else color)
            }
        }
    }
}

// ---------- Pieces ----------

@Composable
private fun PhaseBanner(text: String, color: Color) {
    val c by animateColorAsState(color, label = "phase")
    Row(
        Modifier.clip(CircleShape).background(c.copy(alpha = 0.18f)).border(1.dp, c.copy(alpha = 0.5f), CircleShape).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(c, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.4.sp), color = c)
    }
}

@Composable
private fun DarkTile(
    label: String,
    value: String,
    unit: String?,
    sub: String?,
    modifier: Modifier,
    highlight: Boolean = false,
    valueColor: Color = Ink,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (highlight) Red.copy(alpha = 0.14f) else Tile)
            .border(0.5.dp, if (highlight) Red.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.1f), RoundedCornerShape(18.dp))
            .padding(14.dp),
    ) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp), color = Muted, maxLines = 1)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.headlineMedium.tabular(), color = if (highlight) Ink else valueColor, maxLines = 1)
            if (unit != null) Text(" $unit", style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(bottom = 4.dp))
        }
        Text(sub ?: " ", style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1)
    }
}

@Composable
private fun DarkButton(text: String, icon: ImageVector, color: Color, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(CircleShape)
            .background(if (enabled) color else color.copy(alpha = 0.3f))
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = Color.White)
    }
}

@Composable
private fun SmallDarkButton(text: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Ink, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = Ink)
    }
}
