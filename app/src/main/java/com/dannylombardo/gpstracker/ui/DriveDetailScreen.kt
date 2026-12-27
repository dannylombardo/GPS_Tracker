package com.dannylombardo.gpstracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.DriveBin
import com.dannylombardo.gpstracker.data.Driver
import com.dannylombardo.gpstracker.data.RoutePoint
import com.dannylombardo.gpstracker.data.RouteProfile
import com.dannylombardo.gpstracker.data.RouteSmoother
import com.dannylombardo.gpstracker.data.SpeedBand
import com.dannylombardo.gpstracker.data.SpeedRuns
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.ui.theme.RouteColors
import com.dannylombardo.gpstracker.ui.theme.HeroColors
import com.dannylombardo.gpstracker.ui.theme.LocalDarkTheme
import com.dannylombardo.gpstracker.ui.theme.apple
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.SliderDefaults
import androidx.compose.ui.draw.shadow
import com.dannylombardo.gpstracker.ui.theme.tabular
import kotlinx.coroutines.Dispatchers
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.RoundedCornerShape
import com.dannylombardo.gpstracker.trips.Polyline
import androidx.compose.material.icons.rounded.EditRoad
import androidx.compose.material.icons.rounded.Edit
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** A drive's route, its speed colouring and profile, worked out once when its page opens. */
private class RouteData(
    val points: List<LatLon>,
    val stretches: List<ColoredStretch>,
    val profile: RouteProfile,
    /** The fixes in time order, for finding where the car was at a moment. */
    val fixes: List<RoutePoint>,
) {
    /** Whether there's enough of a speed trace to slide along. */
    val canScrub: Boolean get() = profile.speeds.size >= 2 && points.size >= 2

    /** Where the car was at [time], marked in its speed colour with the speed. */
    fun markerAt(time: Long?): MapMarker? {
        if (time == null) return null
        val position = RouteProfile.positionAt(fixes, time) ?: return null
        val speed = profile.speedAt(time)
        return MapMarker(LatLon(position.latitude, position.longitude), SpeedBand.of(speed).color(), formatSpeed(speed))
    }
}

/** Shown on a drive that's in Recently deleted. */
@Composable
private fun BinnedNotice(deletedAt: Long) {
    val days = DriveBin.daysLeft(deletedAt, System.currentTimeMillis())
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Delete, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(
                "In Recently deleted and left out of your totals. " +
                    "It's removed for good in ${if (days == 1) "1 day" else "$days days"} unless you restore it.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** Wraps the trip so "still loading" (no value yet) differs from "deleted" (null trip). */
private class LoadedTrip(val trip: Trip?)

/** Everything about one drive: where it went, how fast, and who drove. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DriveDetailScreen(tripId: Long, viewModel: MainViewModel, onBack: () -> Unit) {
    val loaded by remember(tripId) { viewModel.observeTrip(tripId).map { LoadedTrip(it) } }
        .collectAsStateWithLifecycle(initialValue = null)
    val fuelUps by remember(tripId) { viewModel.fuelUpsForTrip(tripId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val fuelUpStats by viewModel.fuelUpStats.collectAsStateWithLifecycle()
    val cars by viewModel.cars.collectAsStateWithLifecycle()
    val economyByCar by viewModel.economyByCar.collectAsStateWithLifecycle()
    val trip = loaded?.trip
    // What the drive cost in fuel: the car's real L/100km at the last price paid for it.
    val fuelCost: Double? = run {
        val t = trip ?: return@run null
        val economy = t.carId?.let { economyByCar[it] } ?: return@run null
        val per100 = economy.averageLitresPer100Km ?: return@run null
        val price = economy.fuelUps.maxByOrNull { it.time }?.pricePerLitre ?: return@run null
        t.distanceMeters / 100_000.0 * per100 * price
    }
    val primary = MaterialTheme.colorScheme.primary
    val route by produceState<RouteData?>(null, tripId, trip?.isManual, trip?.plannedRoute) {
        val current = loaded ?: return@produceState
        val manual = current.trip?.takeIf { it.isManual }
        if (manual != null) {
            // A trip typed in by hand only has the road route worked out for it, drawn in one colour.
            val line = manual.plannedRoute?.let(Polyline::decode).orEmpty()
            value = RouteData(
                points = line,
                stretches = listOf(ColoredStretch(primary, line)),
                profile = RouteProfile.of(emptyList()),
                fixes = emptyList(),
            )
            return@produceState
        }
        val points = viewModel.routePoints(tripId)
        value = withContext(Dispatchers.Default) {
            // The map draws a smoothed line that curves with the road; the speed chart
            // keeps using the raw fixes so it reads exactly as before.
            val smooth = RouteSmoother.smooth(points)
            RouteData(
                fixes = smooth,
                points = smooth.map { LatLon(it.latitude, it.longitude) },
                stretches = SpeedRuns.of(smooth).map { run ->
                    ColoredStretch(run.band.color(), run.points.map { LatLon(it.latitude, it.longitude) })
                },
                profile = RouteProfile.of(points),
            )
        }
    }
    var fullMap by remember { mutableStateOf(false) }
    // The moment picked on the speed chart or the map slider; both show it and both move it.
    var selectedTime by remember(tripId) { mutableStateOf<Long?>(null) }
    val scroll = rememberScrollState()

    // The full screen map is drawn over the page rather than in a dialog window, so it gets
    // the real system bar insets and its slider sits above the navigation bar.
    Box(Modifier.fillMaxSize()) {
        PageScaffold(
            title = trip?.let { formatDayAndDate(it.startTime) } ?: "Drive",
            scrolled = scroll.value > 0,
            onBack = onBack,
            actions = {
                if (trip?.deletedAt != null) {
                    GlassTextButton("Restore", onClick = { viewModel.restoreTrip(trip.id) })
                } else if (trip != null) {
                    if (trip.isManual) GlassTextButton("Edit", onClick = { viewModel.openManualTrip(trip) })
                    GlassIconButton(
                        Icons.Outlined.Delete,
                        contentDescription = "Delete drive",
                        onClick = { viewModel.moveToBin(trip.id) },
                        tint = MaterialTheme.apple.red,
                    )
                }
            },
        ) { padding ->
            when {
                loaded == null -> Unit
                trip == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Text(
                        "This drive was deleted for good.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(scroll)
                        .padding(padding)
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (trip.deletedAt != null) BinnedNotice(trip.deletedAt)
                    MapPreview(
                        trip,
                        route,
                        selectedTime = selectedTime,
                        onSelect = { selectedTime = it },
                        onExpand = { fullMap = true },
                    )
                    Summary(trip)
                    if (trip.isManual) {
                        ManualTripCard(trip, onEdit = { viewModel.openManualTrip(trip) })
                    } else {
                        Stats(trip, route?.profile, fuelCost)
                    }
                    route?.profile?.takeIf { it.speeds.size >= 2 }?.let { profile ->
                        SpeedCard(
                            profile,
                            selectedTime = selectedTime,
                            onSelect = { selectedTime = it },
                            onClear = { selectedTime = null },
                        )
                    }
                    DriverCard(trip, onAnswer = { viewModel.setDriver(trip.id, it) })
                    if (cars.size > 1 && trip.countsForCar) {
                        CarCard(cars, trip.carId, onPick = { viewModel.setTripCar(trip.id, it) })
                    }
                    if (fuelUps.isNotEmpty()) {
                        SectionTitle("Filled up on this drive")
                        fuelUps.forEach { fuelUp ->
                            FuelUpRow(fuelUp, fuelUpStats[fuelUp.id], onClick = { viewModel.openFuelUp(fuelUp) })
                        }
                    }
                }
            }
        }

        val fullRoute = route
        if (fullMap && fullRoute != null) {
            FullScreenMap(
                fullRoute,
                selectedTime = selectedTime,
                onSelect = { selectedTime = it },
                onClose = { fullMap = false },
            )
        }
    }
}

@Composable
private fun MapPreview(trip: Trip, route: RouteData?, selectedTime: Long?, onSelect: (Long) -> Unit, onExpand: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MapBox(trip.id, route, selectedTime, onExpand, isManual = trip.isManual)
        if (route != null && route.canScrub) {
            DriveSlider(route.profile, selectedTime, onSelect)
        }
    }
}

@Composable
private fun MapBox(tripId: Long, route: RouteData?, selectedTime: Long?, onExpand: () -> Unit, isManual: Boolean) {
    Box(
        Modifier
            // Grows out of the route thumbnail on the drive's row.
            .sharedElementBounds(driveMapKey(tripId))
            .fillMaxWidth()
            .height(260.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.apple.fill)
            .border(glassEdge(), MaterialTheme.shapes.large),
        contentAlignment = Alignment.Center,
    ) {
        when {
            route == null -> CircularProgressIndicator()
            route.points.size < 2 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Map, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    if (isManual) "Added by hand without a route" else "No route was recorded for this drive",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> {
                val satellite = MapTypePrefs.satellite()
                RouteMap(
                    points = route.points,
                    routeColor = MaterialTheme.colorScheme.primary,
                    dark = LocalDarkTheme.current,
                    modifier = Modifier.fillMaxSize(),
                    stretches = route.stretches,
                    marker = route.markerAt(selectedTime),
                    satellite = satellite,
                )
                // Keeps the preview still while the page scrolls; a tap opens the full map.
                Box(Modifier.matchParentSize().clickable(onClick = onExpand))
                GlassIconButton(
                    Icons.Rounded.OpenInFull,
                    contentDescription = "Full screen map",
                    onClick = onExpand,
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                    size = 36.dp,
                    iconSize = 18.dp,
                )
                if (!isManual) SpeedLegend(Modifier.align(Alignment.TopStart).padding(10.dp))
                MapTypeButton(
                    satellite,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                    size = 36.dp,
                    iconSize = 18.dp,
                )
                MapAttribution(satellite, Modifier.align(Alignment.BottomStart))
            }
        }
    }
}

@Composable
private fun FullScreenMap(route: RouteData, selectedTime: Long?, onSelect: (Long) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val satellite = MapTypePrefs.satellite()
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        RouteMap(
            points = route.points,
            routeColor = MaterialTheme.colorScheme.primary,
            dark = LocalDarkTheme.current,
            modifier = Modifier.fillMaxSize(),
            stretches = route.stretches,
            marker = route.markerAt(selectedTime),
            fullScreen = true,
            satellite = satellite,
        )
        Column(
            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (route.fixes.isNotEmpty()) SpeedLegend()
            MapTypeButton(satellite)
        }
        GlassIconButton(
            Icons.Rounded.Close,
            contentDescription = "Close map",
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(12.dp),
        )
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()) {
            MapAttribution(satellite)
            if (route.canScrub) {
                GlassCard(
                    modifier = Modifier
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                        .shadow(16.dp, MaterialTheme.shapes.large),
                    shape = MaterialTheme.shapes.large,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp),
                ) {
                    DriveSlider(route.profile, selectedTime, onSelect)
                }
            }
        }
    }
}

/**
 * A slider along the drive, start to end. Dragging it moves a marker along the route
 * showing the speed there, and moves the line on the speed chart with it.
 */
@Composable
private fun DriveSlider(
    profile: RouteProfile,
    selectedTime: Long?,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val start = profile.speeds.first().time
    val end = profile.speeds.last().time
    val span = (end - start).coerceAtLeast(1)
    val fraction = selectedTime?.let { ((it - start).toFloat() / span).coerceIn(0f, 1f) } ?: 0f
    Column(modifier) {
        if (selectedTime != null) {
            MomentReadout(profile, selectedTime)
        } else {
            Text(
                "Slide to see your speed anywhere on the route",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        // A light tick each time the slider crosses into another speed colour.
        val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
        var lastBand by remember { mutableStateOf<SpeedBand?>(null) }
        Slider(
            value = fraction,
            onValueChange = {
                val time = start + (it * span).toLong()
                val band = SpeedBand.of(profile.speedAt(time))
                if (lastBand != null && band != lastBand) {
                    haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                }
                lastBand = band
                onSelect(time)
            },
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.apple.fill,
            ),
        )
    }
}

/** The speed at a picked moment, with its speed colour, and the time. */
@Composable
private fun MomentReadout(profile: RouteProfile, time: Long, modifier: Modifier = Modifier) {
    val speed = profile.speedAt(time)
    Row(modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(SpeedBand.of(speed).color(), CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(formatSpeed(speed), style = MaterialTheme.typography.titleMedium.tabular())
        Spacer(Modifier.width(8.dp))
        Text(
            formatTimeWithSeconds(time),
            style = MaterialTheme.typography.bodyMedium.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** What the route colours mean, in km/h. */
@Composable
private fun SpeedLegend(modifier: Modifier = Modifier) {
    Row(
        modifier
            .shadow(6.dp, CircleShape)
            .background(glassFill(), CircleShape)
            .border(glassEdge(strong = true), CircleShape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpeedBand.entries.forEach { band ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(width = 12.dp, height = 4.dp).background(band.color(), CircleShape))
                Spacer(Modifier.width(4.dp))
                Text(
                    band.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Text(
            "km/h",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** OpenStreetMap's licence asks for this credit wherever its map is shown. */
@Composable
private fun MapAttribution(satellite: Boolean, modifier: Modifier = Modifier) {
    Text(
        if (satellite) SATELLITE_ATTRIBUTION else MAP_ATTRIBUTION,
        style = MaterialTheme.typography.labelSmall,
        color = if (LocalDarkTheme.current) Color(0xFFBDC1C6) else Color(0xFF3C4043),
        modifier = modifier
            .padding(8.dp)
            .background(
                if (LocalDarkTheme.current) Color(0xFF1D2025).copy(alpha = 0.8f) else Color.White.copy(alpha = 0.8f),
                CircleShape,
            )
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** Flips the drive maps between the drawn map and satellite photos. Shows what a tap switches to. */
@Composable
private fun MapTypeButton(satellite: Boolean, modifier: Modifier = Modifier, size: Dp = 40.dp, iconSize: Dp = 24.dp) {
    val context = LocalContext.current
    GlassIconButton(
        if (satellite) Icons.Rounded.Map else Icons.Rounded.SatelliteAlt,
        contentDescription = if (satellite) "Show map" else "Show satellite",
        onClick = { MapTypePrefs.setSatellite(context, !satellite) },
        modifier = modifier,
        size = size,
        iconSize = iconSize,
    )
}

/** Distance front and centre, with when it started and ended. */
@Composable
private fun Summary(trip: Trip) {
    val end = trip.endTime ?: trip.startTime
    GlassCard(contentPadding = PaddingValues(20.dp)) {
      Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            CountingKm(trip.distanceMeters, style = MaterialTheme.typography.displayMedium)
            Spacer(Modifier.weight(1f))
            Text(
                (if (trip.isManual) "about " else "") + formatDuration(end - trip.startTime),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TimePoint(RouteColors.start, trip.fromPlace.takeIf { trip.isManual } ?: "Start", formatTime(trip.startTime))
            Box(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
                    .height(2.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant, CircleShape),
            )
            TimePoint(
                RouteColors.end,
                (if (trip.isRoundTrip) trip.fromPlace else trip.toPlace).takeIf { trip.isManual } ?: "End",
                formatTime(end),
            )
        }
      }
    }
}

/** In place of the speed stats on a trip typed in by hand: what it was, and a way to change it. */
@Composable
private fun ManualTripCard(trip: Trip, onEdit: () -> Unit) {
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(36.dp).background(MaterialTheme.apple.blue, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.EditRoad, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Added by hand", style = MaterialTheme.typography.titleMedium)
                    manualRouteLabel(trip)?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Text(
                "The phone didn't record this one, so the kilometres come from the road route " +
                    "(or what you typed) and the times are an estimate. It has no speed trace.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TintedButton("Edit trip", onClick = onEdit, icon = Icons.Rounded.Edit, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TimePoint(color: Color, label: String, time: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(time, style = MaterialTheme.typography.titleSmall)
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 140.dp),
            )
        }
    }
}

@Composable
private fun Stats(trip: Trip, profile: RouteProfile?, fuelCost: Double?) {
    val moving = profile?.movingMillis?.takeIf { it > 0 }
    val movingAverage = profile?.movingAverageMetersPerSecond(trip.distanceMeters)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val top = trip.topSpeedMetersPerSecond
        if (top != null) {
            // The dial already shows top and average speed, so the tiles below add new figures instead.
            Dash(top * 3.6, trip.averageSpeedMetersPerSecond?.times(3.6))
        } else {
            StatRow {
                StatTile(
                    Icons.Rounded.Speed,
                    "Average speed",
                    formatSpeed(trip.averageSpeedMetersPerSecond),
                    Modifier.weight(1f),
                    MaterialTheme.apple.blue,
                )
                StatTile(
                    Icons.AutoMirrored.Rounded.TrendingUp,
                    "Top speed",
                    formatSpeed(trip.topSpeedMetersPerSecond),
                    Modifier.weight(1f),
                    MaterialTheme.apple.red,
                )
            }
        }
        StatRow {
            StatTile(Icons.Rounded.Timer, "Moving", moving?.let { formatDuration(it) } ?: "–", Modifier.weight(1f), MaterialTheme.apple.green)
            StatTile(
                Icons.Rounded.PauseCircleOutline,
                "Stopped",
                profile?.let { formatDuration(it.stoppedMillis, zero = "0 min") } ?: "–",
                Modifier.weight(1f),
                MaterialTheme.apple.orange,
            )
        }
        if (movingAverage != null || fuelCost != null) {
            StatRow {
                if (movingAverage != null) {
                    StatTile(
                        Icons.Rounded.Speed,
                        "Avg while moving",
                        formatSpeed(movingAverage),
                        Modifier.weight(1f),
                        MaterialTheme.apple.blue,
                    )
                }
                if (fuelCost != null) {
                    StatTile(
                        Icons.Rounded.LocalGasStation,
                        "Fuel cost, about",
                        formatMoney(fuelCost),
                        Modifier.weight(1f),
                        MaterialTheme.apple.orange,
                    )
                }
            }
        }
    }
}

/**
 * The drive's speedometer on a carbon dashboard: the needle swings up to the top speed,
 * a dot on the rim marks the average, and the rim is painted in the map's speed colours.
 */
@Composable
private fun Dash(topKmh: Double, averageKmh: Double?) {
    val max = gaugeMax(topKmh * 1.1, 20.0, 120.0)
    val onHero = HeroColors.content
    HeroCard(HeroColors.carbon) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Gauge(
                value = topKmh.toFloat(),
                max = max,
                valueText = String.format(java.util.Locale.getDefault(), "%.0f", topKmh),
                unit = "km/h top",
                zones = listOf(
                    GaugeZone(0f, 10f, SpeedBand.CRAWLING.color()),
                    GaugeZone(10f, 50f, SpeedBand.SLOW.color()),
                    GaugeZone(50f, 90f, SpeedBand.FAST.color()),
                    GaugeZone(90f, max, SpeedBand.FASTEST.color()),
                ),
                marker = averageKmh?.toFloat(),
                majorStep = if (max > 160) 40f else 20f,
                content = onHero,
                needle = MaterialTheme.apple.racing,
                modifier = Modifier.weight(1.2f),
            )
            Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                DashReadout("Top speed", formatSpeed(topKmh / 3.6), onHero)
                DashReadout("Average", averageKmh?.let { formatSpeed(it / 3.6) } ?: "–", onHero, dot = true)
            }
        }
    }
}

@Composable
private fun DashReadout(label: String, value: String, color: Color, dot: Boolean = false) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (dot) {
                Box(Modifier.size(7.dp).background(color, CircleShape))
                Spacer(Modifier.width(6.dp))
            }
            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = color.copy(alpha = 0.7f))
        }
        Text(value, style = MaterialTheme.typography.titleLarge.tabular(), color = color)
    }
}

/** The speed chart. Tap or drag across it to read the speed at any moment, like a stock chart. */
@Composable
private fun SpeedCard(profile: RouteProfile, selectedTime: Long?, onSelect: (Long) -> Unit, onClear: () -> Unit) {
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                if (selectedTime != null) {
                    MomentReadout(profile, selectedTime, Modifier.weight(1f))
                    IconButton(onClick = onClear, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                    }
                } else {
                    Text("Speed", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text("km/h", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            SpeedChart(profile, selectedTime = selectedTime, onSelect = onSelect)
            Row {
                Text(
                    formatTime(profile.speeds.first().time),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    formatTime(profile.speeds.last().time),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DriverCard(trip: Trip, onAnswer: (Driver) -> Unit) {
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Who was driving?", style = MaterialTheme.typography.titleMedium)
            SegmentedControl(
                options = Driver.entries.map { it.label },
                selected = trip.driver?.ordinal,
                onSelect = { onAnswer(Driver.entries[it]) },
            )
            Text(
                when (trip.driver) {
                    null -> "Not answered yet, so it counts as yours for now."
                    Driver.ME -> "Counts towards your weekly totals and the car's fuel economy."
                    Driver.SOMEONE_ELSE -> "Left out of your weekly totals, but its km still count towards the car's fuel economy."
                    Driver.NOT_MY_CAR -> "Wasn't in your car, so it counts towards nothing: not your totals, not fuel economy."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Which car this drive was in; switching it moves the kilometres to that car's numbers. */
@Composable
private fun CarCard(cars: List<Car>, carId: Long?, onPick: (Long) -> Unit) {
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Which car?", style = MaterialTheme.typography.titleMedium)
            CarChoiceChips(cars, selectedId = carId, onSelect = onPick)
            Text(
                "Counts towards this car's totals and fuel economy.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
