package com.dannylombardo.gpstracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dannylombardo.gpstracker.data.Driver
import com.dannylombardo.gpstracker.data.FuelEconomy
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.ui.theme.DriveRowDesign
import com.dannylombardo.gpstracker.ui.theme.FuelRowDesign
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.tabular

/*
 * The other designs for drive and fill-up rows (the originals are DriveRow in
 * DrivesScreen.kt and FuelUpRow in FuelScreen.kt). They show the same facts and open
 * the same pages; all are opaque so swiping one into the bin looks the same.
 */

/** The time range, and how long and how fast (or the places, for a trip added by hand). */
private fun driveSubtitle(trip: Trip, carName: String?): String {
    val end = trip.endTime ?: trip.startTime
    return (if (trip.isManual) manualRouteLabel(trip) ?: "Added by hand" else
        "${formatDuration(end - trip.startTime)} · avg ${formatSpeed(trip.averageSpeedMetersPerSecond)}") +
        (carName?.let { " · $it" } ?: "")
}

/** The "Who drove?", "Someone else" and "Added by hand" tags. */
@Composable
private fun DrivePills(trip: Trip) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        when (val driver = trip.driver) {
            null -> Pill("Who drove?", MaterialTheme.apple.orange.copy(alpha = 0.16f), MaterialTheme.apple.orange)
            Driver.SOMEONE_ELSE, Driver.NOT_MY_CAR ->
                Pill(driver.label, MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
            Driver.ME -> Unit
        }
        if (trip.isManual) Pill("Added by hand", MaterialTheme.apple.blue.copy(alpha = 0.14f), MaterialTheme.apple.blue)
    }
}

@Composable
internal fun AltDriveRow(design: DriveRowDesign, trip: Trip, carName: String?, viewModel: MainViewModel, onClick: () -> Unit) {
    val dim = Modifier.alpha(if (trip.countsAsMine) 1f else 0.55f)
    when (design) {
        DriveRowDesign.BigMap -> BigMapDriveRow(trip, carName, viewModel, onClick, dim)
        DriveRowDesign.Compact -> CompactDriveRow(trip, carName, onClick, dim)
        DriveRowDesign.Timeline, DriveRowDesign.Classic -> TimelineDriveRow(trip, carName, onClick, dim)
    }
}

/** A wide route preview with the distance on it, the details underneath. */
@Composable
private fun BigMapDriveRow(trip: Trip, carName: String?, viewModel: MainViewModel, onClick: () -> Unit, modifier: Modifier) {
    val end = trip.endTime ?: trip.startTime
    val route by produceState<List<LatLon>?>(null, trip.id, trip.plannedRoute) { value = viewModel.routePreview(trip) }
    GlassCard(onClick = onClick, modifier = modifier, contentPadding = PaddingValues(0.dp)) {
        Box(
            Modifier
                .sharedElementBounds(driveMapKey(trip.id))
                .fillMaxWidth()
                .height(140.dp)
                .background(MaterialTheme.apple.fill),
            contentAlignment = Alignment.Center,
        ) {
            val points = route
            if (points != null && points.size >= 2) {
                RouteThumbnail(points, MaterialTheme.colorScheme.primary, Modifier.fillMaxSize().padding(8.dp))
            } else {
                Icon(Icons.Rounded.DirectionsCar, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
            }
            Row(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(kmNumber(trip.distanceMeters), style = MaterialTheme.typography.titleMedium.tabular())
                Text(" km", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("${formatTime(trip.startTime)} – ${formatTime(end)}", style = MaterialTheme.typography.titleSmall)
            Text(
                driveSubtitle(trip, carName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            DrivePills(trip)
        }
    }
}

/** One slim line: a status dot, the times, how long, and the distance. */
@Composable
private fun CompactDriveRow(trip: Trip, carName: String?, onClick: () -> Unit, modifier: Modifier) {
    val end = trip.endTime ?: trip.startTime
    val dot = when {
        trip.driver == null -> MaterialTheme.apple.orange
        trip.isManual -> MaterialTheme.apple.blue
        trip.countsAsMine -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline
    }
    GlassCard(onClick = onClick, modifier = modifier, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(dot, CircleShape))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${formatTime(trip.startTime)} – ${formatTime(end)}",
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                )
                Text(
                    driveSubtitle(trip, carName) + when (trip.driver) {
                        null -> " · who drove?"
                        Driver.SOMEONE_ELSE, Driver.NOT_MY_CAR -> " · ${trip.driver?.label?.lowercase()}"
                        else -> ""
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(formatKm(trip.distanceMeters), style = MaterialTheme.typography.titleMedium.tabular())
        }
    }
}

/** Times down the left, a line joining the drives like a journey log, details on the right. */
@Composable
private fun TimelineDriveRow(trip: Trip, carName: String?, onClick: () -> Unit, modifier: Modifier) {
    val end = trip.endTime ?: trip.startTime
    val line = MaterialTheme.colorScheme.outlineVariant
    val dot = if (trip.driver == null) MaterialTheme.apple.orange else MaterialTheme.colorScheme.primary
    Row(
        modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick),
    ) {
        Column(Modifier.width(64.dp).padding(top = 12.dp), horizontalAlignment = Alignment.End) {
            Text(formatTime(trip.startTime), style = MaterialTheme.typography.labelLarge.tabular(), maxLines = 1)
            Text(
                formatTime(end),
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Box(
            Modifier
                .width(28.dp)
                .fillMaxHeight()
                .drawBehind {
                    val x = size.width / 2
                    drawLine(line, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
                    drawCircle(dot, radius = 7.dp.toPx(), center = Offset(x, 20.dp.toPx()))
                    drawCircle(Color.White, radius = 3.dp.toPx(), center = Offset(x, 20.dp.toPx()))
                },
        )
        GlassCard(modifier = Modifier.weight(1f).padding(vertical = 4.dp), contentPadding = PaddingValues(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        driveSubtitle(trip, carName),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    DrivePills(trip)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(kmNumber(trip.distanceMeters), style = MaterialTheme.typography.titleLarge.tabular())
                    Text("km", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun AltFuelUpRow(
    design: FuelRowDesign,
    fuelUp: FuelUp,
    stats: FuelEconomy.FuelUpStats?,
    carName: String?,
    onClick: (() -> Unit)?,
) {
    when (design) {
        FuelRowDesign.Receipt -> ReceiptFuelUpRow(fuelUp, stats, carName, onClick)
        FuelRowDesign.Compact, FuelRowDesign.Classic -> CompactFuelUpRow(fuelUp, stats, carName, onClick)
    }
}

/** One slim line: the day, litres and economy, and what it cost. */
@Composable
private fun CompactFuelUpRow(fuelUp: FuelUp, stats: FuelEconomy.FuelUpStats?, carName: String?, onClick: (() -> Unit)?) {
    GlassCard(onClick = onClick, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.LocalGasStation, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    fuelUp.stationName ?: formatDayAndDate(fuelUp.time),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(
                        if (fuelUp.stationName != null) formatDayAndDate(fuelUp.time) else null,
                        formatLitres(fuelUp.litres) + if (fuelUp.isFullTank) "" else " part",
                        stats?.litresPer100Km?.let(::formatConsumption),
                        carName,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(formatMoney(fuelUp.totalCost), style = MaterialTheme.typography.titleMedium.tabular())
        }
    }
}

/** Like the slip from the pump: station on top, dotted lines, a line per figure and the total. */
@Composable
private fun ReceiptFuelUpRow(fuelUp: FuelUp, stats: FuelEconomy.FuelUpStats?, carName: String?, onClick: (() -> Unit)?) {
    val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp)
    val faint = MaterialTheme.colorScheme.onSurfaceVariant
    GlassCard(onClick = onClick, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)) {
        Text(
            (fuelUp.stationName ?: "Fill-up").uppercase(),
            style = mono.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 1.sp),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "${formatDayAndDate(fuelUp.time)}  ${formatTime(fuelUp.time)}" + (carName?.let { "  $it" } ?: ""),
            style = mono.copy(color = faint, fontSize = 12.sp),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        DottedRule()
        ReceiptLine(if (fuelUp.isFullTank) "LITRES (FULL)" else "LITRES (PART)", formatLitres(fuelUp.litres), mono)
        ReceiptLine("PRICE / L", formatPricePerLitre(fuelUp.pricePerLitre), mono)
        stats?.distanceSincePreviousMeters?.let { ReceiptLine("KM SINCE LAST", formatKm(it), mono) }
        stats?.litresPer100Km?.let { ReceiptLine("L/100KM", consumptionNumber(it), mono) }
        stats?.costPerKm?.let { ReceiptLine("COST / KM", formatCostPerKm(it), mono) }
        DottedRule()
        ReceiptLine("TOTAL", formatMoney(fuelUp.totalCost), mono.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp))
    }
}

@Composable
private fun ReceiptLine(label: String, value: String, style: TextStyle) {
    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Text(label, style = style, modifier = Modifier.weight(1f), maxLines = 1)
        Text(value, style = style, maxLines = 1)
    }
}

@Composable
private fun DottedRule() {
    val color = MaterialTheme.colorScheme.outline
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .height(1.dp)
            .drawBehind {
                drawLine(
                    color,
                    Offset(0f, 0f),
                    Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
                )
            },
    )
}
