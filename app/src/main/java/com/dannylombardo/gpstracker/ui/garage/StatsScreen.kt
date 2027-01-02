package com.dannylombardo.gpstracker.ui.garage

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Co2
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.garage.FunStats
import com.dannylombardo.gpstracker.garage.Records
import com.dannylombardo.gpstracker.ui.CountingKm
import com.dannylombardo.gpstracker.ui.GlassCard
import com.dannylombardo.gpstracker.ui.HeroCard
import com.dannylombardo.gpstracker.ui.LargeTitle
import com.dannylombardo.gpstracker.ui.SectionTitle
import com.dannylombardo.gpstracker.ui.formatDuration
import com.dannylombardo.gpstracker.ui.formatMoney
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.tabular
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** The Stats tab: lifetime totals, badges, personal bests, driving score, fun facts, recaps and places. */
@Composable
internal fun StatsScreen(vm: GarageViewModel, listState: LazyListState, padding: PaddingValues) {
    val summary by vm.funStats.collectAsStateWithLifecycle()
    val bests by vm.bests.collectAsStateWithLifecycle()
    val badges by vm.badges.collectAsStateWithLifecycle()
    val score by vm.score.collectAsStateWithLifecycle()
    val places by vm.places.collectAsStateWithLifecycle()
    val periods by vm.recapPeriods.collectAsStateWithLifecycle()
    val openRecords = { vm.open(GaragePage.Records) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {

        if (summary?.driveCount == 0) {
            // Nothing driven yet: say what fills this page instead of rows of zeros.
            item(key = "empty") {
                com.dannylombardo.gpstracker.ui.GlassCard {
                    Text("Your stats start with your first drive", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Lifetime kilometres, personal bests, badges and monthly recaps fill in here as you drive.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        summary?.takeIf { it.driveCount > 0 }?.let { f -> item(key = "lifetime") { LifetimeCard(f) } }

        item(key = "badges-title") {
            SectionTitle(
                "Badges",
                trailing = if (badges.isEmpty()) null else "${badges.count { it.unlocked }} of ${badges.size}",
                action = "See all",
                onAction = openRecords,
            )
        }
        item(key = "badges") { BadgeShelf(badges) }

        item(key = "bests-title") { SectionTitle("Personal bests", action = "See all", onAction = openRecords) }
        item(key = "bests") {
            RecordsStrip(bests, badges.count { it.unlocked }, badges.size, onClick = openRecords)
        }

        item(key = "score-title") {
            SectionTitle("Your driving", action = "Details", onAction = { vm.open(GaragePage.Score) })
        }
        item(key = "score") { ScorePreview(score, onClick = { vm.open(GaragePage.Score) }) }

        summary?.takeIf { it.driveCount > 0 }?.let { f ->
            item(key = "facts-title") { SectionTitle("Fun facts") }
            val facts = funFacts(f)
            facts.chunked(2).forEachIndexed { i, pair ->
                item(key = "facts-$i") {
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        pair.forEach { FactTile(it, Modifier.weight(1f).fillMaxHeight()) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        item(key = "wrapped-title") { SectionTitle("Recaps") }
        item(key = "wrapped") {
            RecapStrip(periods.first.take(6), periods.second.take(3), onOpen = { vm.open(GaragePage.Wrapped(it)) })
        }

        item(key = "places") {
            val p = places
            GlassCard(onClick = { vm.open(GaragePage.Places) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Icons.Rounded.Place, MaterialTheme.apple.teal)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Places & commute", style = MaterialTheme.typography.titleMedium)
                        val commute = p?.toWork
                        Text(
                            when {
                                commute != null -> "Home to work: ${formatDuration(commute.averageMillis)} on average"
                                p != null && p.places.isNotEmpty() -> "${p.places.size} regular spots found"
                                else -> "Your regular spots show up after a few drives"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Every kilometre you've driven, counting up once per app launch, and how far that is around the Earth. */
@Composable
private fun LifetimeCard(f: FunStats.Summary) {
    val white = MaterialTheme.colorScheme.onSurface
    HeroCard(GarageColors.night, watermark = Icons.Rounded.Public) {
        GaugeLabel(
            f.firstDrive?.let { "All time · since ${it.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))}" } ?: "All time",
            color = white.copy(alpha = 0.75f),
        )
        CountingKm(f.totalKm * 1000, color = white, once = "stats-total")
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            LightFigure("Drives", f.driveCount.toString())
            LightFigure("Behind the wheel", formatDuration(f.totalMillis, zero = "0 min"))
            LightFigure("Days driven", f.daysDriven.toString())
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val laps = f.earthLaps
            Text(
                when {
                    laps >= 1 -> String.format(Locale.getDefault(), "%.2f times around the Earth", laps)
                    else -> "${(laps * 100).roundToInt()}% of the way around the Earth"
                },
                style = MaterialTheme.typography.titleSmall,
                color = white,
            )
            ProgressBar(laps - laps.toInt(), MaterialTheme.colorScheme.primary, height = 6.dp)
        }
    }
}

@Composable
private fun LightFigure(label: String, value: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleMedium.tabular(), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        GaugeLabel(label, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
    }
}

/** Badges side by side: the ones you've earned first, then the closest to unlocking. */
@Composable
private fun BadgeShelf(badges: List<Records.Badge>) {
    if (badges.isEmpty()) {
        GlassCard {
            Text(
                "Badges show up after your first drive.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val sorted = badges.sortedWith(compareByDescending<Records.Badge> { it.unlocked }.thenByDescending { it.progress })
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val share = badges.count { it.unlocked }.toDouble() / badges.size
        ProgressBar(share, MaterialTheme.apple.yellow, height = 6.dp)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            sorted.forEach { BadgeCard(it, Modifier.width(156.dp).fillMaxHeight()) }
        }
    }
}

private data class Fact(val icon: ImageVector, val tint: @Composable () -> Color, val value: String, val label: String)

private fun funFacts(f: FunStats.Summary): List<Fact> {
    val locale = Locale.getDefault()
    val hourFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    return buildList {
        f.favouriteWeekday?.let {
            add(Fact(Icons.Rounded.Event, { MaterialTheme.apple.blue }, it.getDisplayName(TextStyle.FULL, locale), "Favourite day to drive"))
        }
        f.favouriteHour?.let {
            add(Fact(Icons.Rounded.Schedule, { MaterialTheme.apple.indigo }, LocalTime.of(it, 0).format(hourFormat), "Favourite hour on the road"))
        }
        f.busiestMonth?.let {
            add(
                Fact(
                    Icons.Rounded.CalendarMonth,
                    { MaterialTheme.apple.orange },
                    it.month.getDisplayName(TextStyle.SHORT, locale) + " " + it.year,
                    "Busiest month · ${formatKmWhole(f.busiestMonthKm)}",
                ),
            )
        }
        f.averageDriveKm?.let {
            add(Fact(Icons.Rounded.Route, { MaterialTheme.apple.teal }, String.format(locale, "%.1f km", it), "Average drive"))
        }
        f.averageSpeedKmh?.let {
            add(Fact(Icons.Rounded.Speed, { MaterialTheme.apple.red }, "${it.roundToInt()} km/h", "Average speed, all time"))
        }
        f.weekendShare?.let {
            add(Fact(Icons.Rounded.Weekend, { MaterialTheme.apple.green }, "${(it * 100).roundToInt()}%", "Of your km on weekends"))
        }
        add(Fact(Icons.Rounded.Bedtime, { MaterialTheme.apple.indigo }, f.nightDrives.toString(), "Night owl drives (10 pm–5 am)"))
        add(Fact(Icons.Rounded.WbSunny, { MaterialTheme.apple.yellow }, f.earlyDrives.toString(), "Early bird drives (5–7 am)"))
        add(
            Fact(
                Icons.Rounded.DarkMode,
                { MaterialTheme.apple.secondaryLabel },
                if (f.moonShare >= 0.01) "${(f.moonShare * 100).roundToInt()}%" else String.format(locale, "%.2f%%", f.moonShare * 100),
                "Of the way to the Moon",
            ),
        )
        if (f.fillUps > 0) {
            add(Fact(Icons.Rounded.LocalGasStation, { MaterialTheme.apple.orange }, String.format(locale, "%,.0f L", f.litres), "Fuel burned · ${f.fillUps} fill-ups"))
            add(Fact(Icons.Rounded.Payments, { MaterialTheme.apple.green }, formatMoney(f.fuelMoney), "Spent on fuel"))
            add(Fact(Icons.Rounded.Co2, { MaterialTheme.apple.secondaryLabel }, String.format(locale, "%,.0f kg", f.co2Kg), "CO₂ from that fuel"))
        }
    }
}

@Composable
private fun FactTile(fact: Fact, modifier: Modifier) {
    GlassCard(modifier = modifier, contentPadding = PaddingValues(14.dp)) {
        IconTile(fact.icon, fact.tint(), size = 30)
        Spacer(Modifier.height(10.dp))
        Text(fact.value, style = MaterialTheme.typography.titleMedium.tabular(), maxLines = 1)
        Text(fact.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
