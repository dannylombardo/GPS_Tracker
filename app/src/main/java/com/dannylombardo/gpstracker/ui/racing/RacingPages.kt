package com.dannylombardo.gpstracker.ui.racing

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.racing.MetricKind
import com.dannylombardo.gpstracker.racing.Metrics
import com.dannylombardo.gpstracker.racing.RacingCodec
import com.dannylombardo.gpstracker.ui.GlassCard
import com.dannylombardo.gpstracker.ui.GlassIconButton
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.GroupedSection
import com.dannylombardo.gpstracker.ui.HeroCard
import com.dannylombardo.gpstracker.ui.RowDivider
import com.dannylombardo.gpstracker.ui.SectionTitle
import com.dannylombardo.gpstracker.ui.formatDate
import com.dannylombardo.gpstracker.ui.formatTime
import com.dannylombardo.gpstracker.ui.garage.GarageList
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.tabular
import java.util.Locale
import kotlin.math.abs

/** Racing's pages over the whole app: the live timer rises from the bottom, the others slide in. */
@Composable
fun RacingOverlay(vm: RacingViewModel) {
    val page by vm.page.collectAsStateWithLifecycle()
    var shown by remember { mutableStateOf(page) }
    if (page != null) shown = page
    val isLive = shown == RacingPage.Live
    AnimatedVisibility(
        visible = page != null,
        enter = if (isLive) slideInVertically(tween(380)) { it } + fadeIn() else slideInHorizontally(tween(380)) { it } + fadeIn(),
        exit = if (isLive) slideOutVertically(tween(320)) { it } + fadeOut() else slideOutHorizontally(tween(320)) { it } + fadeOut(),
        modifier = Modifier.fillMaxSize(),
    ) {
        BackHandler(enabled = page != null, onBack = vm::close)
        when (val p = shown) {
            RacingPage.Live -> LiveRacingScreen(vm, onBack = vm::close)
            is RacingPage.Run -> RunScreen(vm, p.id)
            is RacingPage.Session -> SessionScreen(vm, p.id)
            null -> Unit
        }
    }
}

@Composable
private fun RunScreen(vm: RacingViewModel, id: Long) {
    val runs by vm.runs.collectAsStateWithLifecycle()
    val mph by vm.mph.collectAsStateWithLifecycle()
    val bests by vm.bests.collectAsStateWithLifecycle()
    val r = runs.firstOrNull { it.run.id == id }
    var confirm by remember { mutableStateOf(false) }
    val title = when {
        r == null -> "Run"
        r.run.mode == "drag" -> "Run from a stop"
        else -> "Roll-on " + (Metrics.def(r.run.mode)?.label ?: "")
    }
    GarageList(
        title = title,
        onBack = vm::close,
        subtitle = r?.let { "${formatDate(it.run.startedAt)} at ${formatTime(it.run.startedAt)}" },
        actions = { if (r != null) GlassIconButton(Icons.Rounded.Delete, contentDescription = "Delete run", onClick = { confirm = true }) },
    ) {
        if (r == null) return@GarageList
        val trace = RacingCodec.trace(r.run.trace)
        val headline = listOf("0-60mph", "0-100kmh", "1/4mi").mapNotNull { mid -> r.metric(mid)?.let { mid to it } }
            .ifEmpty { r.metrics.take(1).map { it.id to it } }
        item(key = "hero") {
            val red = MaterialTheme.apple.racing
            HeroCard(listOf(red, red.copy(red = 0.55f, green = 0f, blue = 0f))) {
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    headline.forEach { (mid, m) ->
                        Column {
                            Text(Metrics.def(mid)?.label ?: mid, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
                            Text(formatRunSeconds(m.seconds), style = MaterialTheme.typography.headlineSmall.tabular(), color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                Text(
                    listOfNotNull(
                        "Top " + formatSpeedIn(r.run.peakSpeed, mph),
                        String.format(Locale.getDefault(), "peak %.2f g", r.run.peakG),
                        String.format(Locale.getDefault(), "%.0f m", r.run.distance),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }
        }
        if (trace.size > 1) {
            item(key = "chart") {
                GlassCard {
                    Text("Speed", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${speedUnit(mph)} over ${String.format(Locale.getDefault(), "%.1f", trace.last().t)} s",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    RunChart(trace, MaterialTheme.apple.racing, MaterialTheme.colorScheme.outlineVariant, mph, Modifier.fillMaxWidth().height(180.dp))
                }
            }
        }
        val groups = listOf(
            "Acceleration" to MetricKind.Speed,
            "Distance" to MetricKind.Distance,
            "Roll-on" to MetricKind.Range,
            "Braking" to MetricKind.Braking,
        )
        groups.forEach { (name, kind) ->
            val inGroup = Metrics.all.filter { it.kind == kind }.mapNotNull { def -> r.metric(def.id)?.let { def to it } }
            if (inGroup.isEmpty()) return@forEach
            item(key = "group-$name") {
                GroupedSection(header = name) {
                    inGroup.forEachIndexed { i, (def, m) ->
                        if (i > 0) RowDivider(inset = 16.dp)
                        val isBest = bests.any { it.id == def.id && it.runId == r.run.id }
                        val detail = when (kind) {
                            MetricKind.Distance -> m.speed?.let { "Trap speed " + formatSpeedIn(it, mph) }
                            MetricKind.Braking -> m.meters?.let { String.format(Locale.getDefault(), "Stopped in %.1f m", it) }
                            else -> m.meters?.let { String.format(Locale.getDefault(), "Over %.0f m", it) }
                        }
                        GroupedRow(
                            def.label + if (isBest) "  ★" else "",
                            subtitle = detail,
                            value = formatRunSeconds(m.seconds),
                        )
                    }
                }
            }
        }
        item(key = "quality") {
            GroupedSection(header = "Signal and conditions", footer = "Times use the receiver's Doppler speed, shaped between fixes by the accelerometer, with every crossing interpolated. Above 2% grade a run is helped or held back by the hill.") {
                GroupedRow("GPS rate", value = String.format(Locale.getDefault(), "%.1f Hz", r.run.gpsHz))
                RowDivider(inset = 16.dp)
                GroupedRow("Speed accuracy", value = r.run.speedAccuracy?.let { String.format(Locale.getDefault(), "±%.1f km/h", it * 3.6) } ?: "–")
                RowDivider(inset = 16.dp)
                GroupedRow("Position accuracy", value = r.run.accuracy?.let { String.format(Locale.getDefault(), "±%.1f m", it) } ?: "–")
                RowDivider(inset = 16.dp)
                GroupedRow("Satellites", value = r.run.satellites?.toString() ?: "–")
                RowDivider(inset = 16.dp)
                GroupedRow("Accelerometer fusion", value = if (r.run.accelUsed) "Used" else "Not needed")
                RowDivider(inset = 16.dp)
                GroupedRow(
                    "Road grade",
                    value = r.run.gradePercent?.let { String.format(Locale.getDefault(), "%+.1f%%", it) } ?: "–",
                    titleColor = if ((r.run.gradePercent?.let { abs(it) } ?: 0.0) > 2) MaterialTheme.apple.orange else MaterialTheme.colorScheme.onSurface,
                )
                RowDivider(inset = 16.dp)
                GroupedRow("Rollout", value = if (r.run.rollout) "1 ft" else "Off")
                RowDivider(inset = 16.dp)
                GroupedRow("Signal", value = gpsGradeLabel(runGrade(r)))
            }
        }
    }
    if (confirm && r != null) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Delete this run?") },
            text = { Text("It comes off your bests too.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    vm.deleteRun(r.run.id)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SessionScreen(vm: RacingViewModel, id: Long) {
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val mph by vm.mph.collectAsStateWithLifecycle()
    val s = sessions.firstOrNull { it.session.id == id }
    var confirm by remember { mutableStateOf(false) }
    GarageList(
        title = s?.track?.name ?: "Session",
        onBack = vm::close,
        subtitle = s?.let { "${formatDate(it.session.startedAt)} at ${formatTime(it.session.startedAt)}" },
        actions = { if (s != null) GlassIconButton(Icons.Rounded.Delete, contentDescription = "Delete session", onClick = { confirm = true }) },
    ) {
        if (s == null) return@GarageList
        val best = s.best
        item(key = "hero") {
            val green = Color(0xFF0B7A3E)
            HeroCard(listOf(green, Color(0xFF053D20))) {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Column {
                        Text("Best lap", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
                        Text(best?.let { formatLap(it.time) } ?: "–", style = MaterialTheme.typography.headlineMedium.tabular(), color = MaterialTheme.colorScheme.onSurface)
                    }
                    Column {
                        Text("Laps", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
                        Text("${s.laps.size}", style = MaterialTheme.typography.headlineMedium.tabular(), color = MaterialTheme.colorScheme.onSurface)
                    }
                    val avg = s.laps.takeIf { it.isNotEmpty() }?.map { it.time }?.average()
                    Column {
                        Text("Average", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
                        Text(avg?.let { formatLap(it) } ?: "–", style = MaterialTheme.typography.headlineMedium.tabular(), color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                val trackBest = s.track?.bestLapTime
                if (trackBest != null) {
                    Text("Track record ${formatLap(trackBest)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f))
                }
            }
        }
        // Theoretical best: your best sectors stitched together.
        val sectorLists = s.laps.map { RacingCodec.numbers(it.sectors) }.filter { it.isNotEmpty() }
        val count = sectorLists.maxOfOrNull { it.size } ?: 0
        if (count > 0 && sectorLists.all { it.size == count }) {
            val bestSectors = (0 until count).map { i -> sectorLists.minOf { it[i] } }
            item(key = "theoretical") {
                GroupedSection(header = "Sectors", footer = "Your best sectors from different laps, added up.") {
                    bestSectors.forEachIndexed { i, t ->
                        if (i > 0) RowDivider(inset = 16.dp)
                        GroupedRow("Sector ${i + 1}", value = String.format(Locale.getDefault(), "%.2f s", t))
                    }
                    RowDivider(inset = 16.dp)
                    GroupedRow("Theoretical best", value = formatLap(bestSectors.sum()), titleColor = MaterialTheme.apple.indigo)
                }
            }
        }
        item(key = "laps-title") { SectionTitle("Laps") }
        items(s.laps, key = { "lap-${it.id}" }) { lap ->
            val isBest = lap.id == best?.id
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${lap.number}", style = MaterialTheme.typography.titleMedium.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(32.dp))
                    Column(Modifier.weight(1f)) {
                        Text(formatLap(lap.time), style = MaterialTheme.typography.titleLarge.tabular(), color = if (isBest) MaterialTheme.apple.indigo else MaterialTheme.colorScheme.onSurface)
                        val sectors = RacingCodec.numbers(lap.sectors)
                        Text(
                            listOfNotNull(
                                sectors.takeIf { it.isNotEmpty() }?.joinToString(" · ") { String.format(Locale.getDefault(), "%.2f", it) },
                                "top " + formatSpeedIn(lap.topSpeed, mph),
                                lap.minSpeed.takeIf { it > 0 }?.let { "min " + formatSpeedIn(it, mph) },
                            ).joinToString("   "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        if (isBest || best == null) "best" else formatDelta(lap.time - best.time),
                        style = MaterialTheme.typography.bodyMedium.tabular(),
                        color = if (isBest) MaterialTheme.apple.indigo else MaterialTheme.apple.red,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
    if (confirm && s != null) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Delete this session?") },
            text = { Text("Its laps are deleted. The track and its best lap stay.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    vm.deleteSession(s.session.id)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}
