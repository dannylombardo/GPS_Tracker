package com.dannylombardo.gpstracker.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.prices.Fuel
import com.dannylombardo.gpstracker.prices.GasPrices
import com.dannylombardo.gpstracker.prices.GasPricesState
import com.dannylombardo.gpstracker.prices.NearStation
import com.dannylombardo.gpstracker.prices.StationPrice
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.tabular
import java.util.Locale

private const val SOURCE_NOTE = "Live prices from the Régie de l'énergie du Québec"

/** Prices as Quebec pumps show them: "164.9¢". */
internal fun formatCents(cents: Double): String = String.format(Locale.getDefault(), "%.1f¢", cents)

private fun formatAgo(fetchedAt: Long?): String? {
    fetchedAt ?: return null
    val minutes = (System.currentTimeMillis() - fetchedAt) / 60_000
    return when {
        minutes < 1 -> "Updated just now"
        minutes < 60 -> "Updated $minutes min ago"
        minutes < 48 * 60 -> "Updated ${minutes / 60} h ago"
        else -> "Updated ${minutes / (24 * 60)} days ago"
    }
}

private fun formatDistance(meters: Double): String =
    if (meters < 1000) "${(meters / 10).toInt() * 10} m" else formatKm(meters)

/** Opens the station in the phone's maps app, ready for directions. */
private fun openInMaps(context: Context, station: StationPrice) {
    val label = Uri.encode(station.title)
    val uri = Uri.parse("geo:${station.latitude},${station.longitude}?q=${station.latitude},${station.longitude}($label)")
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        // No maps app; nothing to do.
    }
}

/** The Fuel tab's card: the cheapest regular and premium near you, and the nearest few stations. */
@Composable
internal fun GasPricesCard(state: GasPricesState, onSeeAll: () -> Unit, onRetry: () -> Unit) {
    val context = LocalContext.current
    val board = state.board
    val here = state.here
    val nearby = remember(board, here) {
        if (board == null || here == null) emptyList() else GasPrices.nearby(board.stations, here.latitude, here.longitude)
    }

    GlassCard(shape = MaterialTheme.shapes.large) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(
                Icons.Rounded.LocalGasStation,
                container = MaterialTheme.apple.green.copy(alpha = 0.16f),
                content = MaterialTheme.apple.green,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Gas prices near you", style = MaterialTheme.typography.titleMedium)
                Text(
                    when {
                        state.loading && board == null -> "Getting today's prices…"
                        state.failed -> (formatAgo(state.fetchedAt)?.let { "$it · offline" } ?: "Couldn't load prices")
                        else -> formatAgo(state.fetchedAt) ?: "Getting today's prices…"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.loading) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }

        Spacer(Modifier.height(12.dp))
        when {
            board == null && state.failed -> {
                Text(
                    "Couldn't reach the Régie de l'énergie. Check your connection.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                TintedButton("Try again", onClick = onRetry, icon = Icons.Rounded.Refresh)
            }
            board == null -> Unit
            here == null -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LocationOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Allow location to see the stations near you. You can still search every station in Quebec.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            nearby.isEmpty() -> Text(
                "No stations report prices within ${(GasPrices.NEARBY_M / 1000).toInt()} km of you.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> {
                val cheapRegular = GasPrices.cheapest(nearby, Fuel.Regular)
                val cheapPremium = GasPrices.cheapest(nearby, Fuel.Premium)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CheapestTile("Regular", cheapRegular, Fuel.Regular, MaterialTheme.apple.green, Modifier.weight(1f)) {
                        cheapRegular?.let { openInMaps(context, it.station) }
                    }
                    CheapestTile("Premium", cheapPremium, Fuel.Premium, MaterialTheme.apple.orange, Modifier.weight(1f)) {
                        cheapPremium?.let { openInMaps(context, it.station) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Closest stations",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                nearby.take(3).forEach { near ->
                    StationRow(
                        near,
                        cheapestRegular = cheapRegular?.station?.regular,
                        cheapestPremium = cheapPremium?.station?.premium,
                        onClick = { openInMaps(context, near.station) },
                    )
                }
            }
        }

        if (board != null) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    SOURCE_NOTE,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TintedButton("All stations", onClick = onSeeAll, icon = Icons.Rounded.Search)
            }
        }
    }
}

@Composable
private fun CheapestTile(
    label: String,
    near: NearStation?,
    fuel: Fuel,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .background(accent.copy(alpha = 0.12f))
            .clickable(enabled = near != null, onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text("Cheapest $label".uppercase(), style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
        val price = near?.station?.price(fuel)
        Text(
            price?.let(::formatCents) ?: "—",
            style = MaterialTheme.typography.headlineMedium.tabular(),
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            near?.station?.title ?: "Not sold nearby",
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        near?.distanceM?.let {
            Text(
                formatDistance(it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A station with its regular and premium prices; the cheapest of the list in green. */
@Composable
private fun StationRow(
    near: NearStation,
    cheapestRegular: Double?,
    cheapestPremium: Double?,
    onClick: () -> Unit,
) {
    val s = near.station
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(s.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(near.distanceM?.let(::formatDistance), s.address.ifBlank { null }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        PriceColumn("Reg", s.regular, best = s.regular != null && s.regular == cheapestRegular)
        Spacer(Modifier.width(12.dp))
        PriceColumn("Prem", s.premium, best = s.premium != null && s.premium == cheapestPremium)
    }
}

@Composable
private fun PriceColumn(label: String, cents: Double?, best: Boolean) {
    Column(horizontalAlignment = Alignment.End, modifier = Modifier.width(56.dp)) {
        Text(
            cents?.let(::formatCents) ?: "—",
            style = MaterialTheme.typography.titleSmall.tabular(),
            color = if (best) MaterialTheme.apple.green else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (best) FontWeight.Bold else FontWeight.Medium,
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Every station in Quebec: nearest or cheapest first, with a search box. */
@Composable
internal fun GasPricesScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val state by viewModel.gasPrices.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val scrolled by listState.scrolledState()
    var query by rememberSaveable { mutableStateOf("") }
    val here = state.here
    // Nearest first when we know where you are, else cheapest regular.
    var sort by rememberSaveable { mutableIntStateOf(if (here != null) 0 else 1) }
    val board = state.board

    val shown = remember(board, here, query, sort) {
        if (board == null) return@remember emptyList()
        val all = GasPrices.withDistance(board.stations, here?.latitude, here?.longitude)
        val picked = when {
            query.isNotBlank() -> all.filter { GasPrices.matches(it.station, query) }
            here != null -> all.filter { (it.distanceM ?: Double.MAX_VALUE) <= 25_000 }
            else -> all
        }
        val byDistance = compareBy<NearStation> { it.distanceM ?: Double.MAX_VALUE }
        val sorted = when (sort) {
            1 -> picked.sortedWith(compareBy<NearStation> { it.station.regular ?: Double.MAX_VALUE }.then(byDistance))
            2 -> picked.sortedWith(compareBy<NearStation> { it.station.premium ?: Double.MAX_VALUE }.then(byDistance))
            else -> picked.sortedWith(byDistance)
        }
        sorted.take(200)
    }
    val cheapestRegular = shown.mapNotNull { it.station.regular }.minOrNull()
    val cheapestPremium = shown.mapNotNull { it.station.premium }.minOrNull()

    PageScaffold(
        title = "Gas prices",
        scrolled = scrolled,
        onBack = onBack,
        actions = {
            GlassIconButton(
                Icons.Rounded.Refresh,
                contentDescription = "Refresh prices",
                onClick = { viewModel.refreshGasPrices(force = true) },
                enabled = !state.loading,
            )
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Search a station, street, town or postal code") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Clear, contentDescription = "Clear search") }
                        }
                    },
                    shape = RoundedCornerShape(28.dp),
                )
            }
            item(key = "sort") {
                SegmentedControl(
                    options = listOf("Nearest", "Regular", "Premium"),
                    selected = sort,
                    onSelect = { sort = it },
                )
            }
            item(key = "summary") {
                Text(
                    listOfNotNull(
                        when {
                            board == null && state.loading -> "Getting today's prices…"
                            board == null -> "Couldn't reach the Régie de l'énergie. Check your connection."
                            query.isNotBlank() -> "${shown.size} stations match"
                            here != null -> "${shown.size} stations within 25 km"
                            else -> "Allow location to sort by distance"
                        },
                        formatAgo(state.fetchedAt),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            items(shown, key = { it.station.id }) { near ->
                GlassCard(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                ) {
                    StationRow(near, cheapestRegular, cheapestPremium, onClick = { openInMaps(context, near.station) })
                }
            }
            if (board != null) {
                item(key = "source") {
                    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "$SOURCE_NOTE. Tap a station for directions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
