package com.dannylombardo.gpstracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.Driver
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.garage.PlaceKind
import com.dannylombardo.gpstracker.trips.ManualTrips
import com.dannylombardo.gpstracker.trips.Place
import com.dannylombardo.gpstracker.trips.PlannedRoute
import com.dannylombardo.gpstracker.trips.Polyline
import com.dannylombardo.gpstracker.ui.theme.HeroColors
import com.dannylombardo.gpstracker.ui.theme.RouteColors
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.tabular
import kotlinx.coroutines.delay

/**
 * The "Add trip" sheet, for a drive the phone didn't record: pick where it left from and
 * where it went, and the road distance is worked out (and can be changed). Slides up over
 * the page like the fill-up sheet. Shown while [draft] isn't null.
 */
@Composable
internal fun ManualTripSheet(
    draft: Trip?,
    cars: List<Car>,
    viewModel: MainViewModel,
    suggestions: List<Pair<Place, PlaceKind?>>,
    onDelete: () -> Unit,
) {
    var shown by remember { mutableStateOf(draft) }
    if (draft != null) shown = draft
    val visible = draft != null
    val scrim by animateFloatAsState(if (visible) 0.4f else 0f, tween(300), label = "scrim")

    if (scrim > 0f) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrim))
                .pointerInput(Unit) { detectTapGestures { viewModel.closeManualTrip() } },
        )
    }
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(tween(380)) { it },
        exit = slideOutVertically(tween(300)) { it },
        modifier = Modifier.fillMaxSize(),
    ) {
        val current = shown ?: return@AnimatedVisibility
        Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 12.dp), contentAlignment = Alignment.BottomCenter) {
            ManualTripForm(current, cars, viewModel, suggestions, onDelete, visible)
        }
    }
}

/** Which end of the trip the place search is filling in. */
private enum class End { From, To }

/** Where the distance lookup is at. */
private sealed interface Lookup {
    data object Idle : Lookup
    data object Working : Lookup
    data object Failed : Lookup
    data class Found(val route: PlannedRoute) : Lookup
}

@Composable
private fun ManualTripForm(
    draft: Trip,
    cars: List<Car>,
    viewModel: MainViewModel,
    suggestions: List<Pair<Place, PlaceKind?>>,
    onDelete: () -> Unit,
    visible: Boolean,
) {
    val context = LocalContext.current
    val isNew = draft.id == 0L
    val saved = remember(draft) { ManualTrips.endpoints(draft) }
    var from by remember(draft) { mutableStateOf(saved.first) }
    var to by remember(draft) { mutableStateOf(saved.second) }
    var roundTrip by remember(draft) { mutableStateOf(draft.isRoundTrip) }
    var time by remember(draft) { mutableLongStateOf(draft.startTime) }
    var carId by remember(draft) { mutableStateOf(draft.carId) }
    var driver by remember(draft) { mutableStateOf(draft.driver ?: Driver.SOMEONE_ELSE) }
    var lookup by remember(draft) {
        mutableStateOf<Lookup>(ManualTrips.routeOf(draft)?.let { Lookup.Found(it) } ?: Lookup.Idle)
    }
    var kmText by remember(draft) { mutableStateOf(if (isNew) "" else plainKm(draft.distanceMeters)) }
    // Set once the distance is typed over, so a new route lookup doesn't overwrite it.
    var kmEdited by remember(draft) { mutableStateOf(false) }
    var searching by remember(draft) { mutableStateOf<End?>(null) }
    // Skips the first lookup when editing a saved trip whose route is already known.
    var lookedUp by remember(draft) { mutableStateOf(from to to) }

    val route = (lookup as? Lookup.Found)?.route
    fun suggestedKm(r: PlannedRoute) = plainKm(ManualTrips.routeDistance(r, roundTrip))

    // Works out the road distance whenever both ends are picked or changed.
    LaunchedEffect(from, to) {
        val a = from
        val b = to
        if (a == null || b == null) {
            lookup = Lookup.Idle
            return@LaunchedEffect
        }
        if (lookedUp == (a to b) && lookup is Lookup.Found) return@LaunchedEffect
        lookedUp = a to b
        lookup = Lookup.Working
        val found = viewModel.planRoute(a, b)
        lookup = found?.let { Lookup.Found(it) } ?: Lookup.Failed
        if (found != null) {
            kmText = suggestedKm(found)
            kmEdited = false
        }
    }

    val km = parseKm(kmText)?.takeIf { it > 0 }
    val canSave = km != null

    fun save() {
        val distance = (km ?: return) * 1000
        viewModel.saveManualTrip(
            ManualTrips.Form(
                from = from,
                to = to,
                startTime = time,
                distanceMeters = distance,
                route = route,
                roundTrip = roundTrip,
                driver = driver,
                carId = carId,
            ),
        )
    }

    BackHandler(enabled = visible) {
        if (searching != null) searching = null else viewModel.closeManualTrip()
    }

    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .shadow(8.dp, sheetShape)
            .clip(sheetShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .pointerInput(Unit) { detectTapGestures { } }
            .imePadding(),
    ) {
        Box(
            Modifier
                .padding(top = 12.dp)
                .size(width = 32.dp, height = 4.dp)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), CircleShape)
                .align(Alignment.CenterHorizontally),
        )
        Box(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 12.dp)) {
            if (searching != null) {
                SheetTextButton("Back", onClick = { searching = null }, modifier = Modifier.align(Alignment.CenterStart))
            } else {
                SheetTextButton("Cancel", onClick = viewModel::closeManualTrip, modifier = Modifier.align(Alignment.CenterStart))
            }
            Text(
                when (searching) {
                    End.From -> "Leaving From"
                    End.To -> "Destination"
                    null -> if (isNew) "Add Trip" else "Trip"
                },
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.align(Alignment.Center),
            )
            if (searching == null) {
                SheetTextButton(
                    "Save",
                    onClick = ::save,
                    enabled = canSave,
                    bold = true,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
        }

        AnimatedContent(
            targetState = searching,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            modifier = Modifier.weight(1f),
            label = "trip-sheet",
        ) { end ->
            if (end != null) {
                PlaceSearchPane(
                    viewModel = viewModel,
                    suggestions = suggestions,
                    initial = (if (end == End.From) from else to)?.name.orEmpty(),
                    onPick = { place ->
                        if (end == End.From) from = place else to = place
                        searching = null
                    },
                )
                return@AnimatedContent
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                if (isNew) {
                    Text(
                        "For a drive the phone didn't record, like when someone else had the car. " +
                            "Pick where it left from and where it went, and the distance is worked out by road.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }

                GroupedSection(header = "Route") {
                    Box {
                        Column {
                            PlaceRow("From", from, RouteColors.start, onClick = { searching = End.From })
                            RowDivider()
                            PlaceRow("To", to, RouteColors.end, onClick = { searching = End.To })
                        }
                        if (from != null || to != null) {
                            Box(
                                Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 16.dp)
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.apple.fill)
                                    .clickable {
                                        val a = from
                                        from = to
                                        to = a
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.SwapVert,
                                    contentDescription = "Swap start and destination",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                    RowDivider(inset = 16.dp)
                    GroupedRow(
                        "Round trip",
                        subtitle = "Drove back to the start afterwards",
                        trailing = {
                            AppSwitch(checked = roundTrip, onCheckedChange = { on ->
                                val current = parseKm(kmText)
                                roundTrip = on
                                if (route != null && !kmEdited) {
                                    kmText = plainKm(ManualTrips.routeDistance(route, on))
                                } else if (current != null) {
                                    kmText = plainKm(current * 1000 * if (on) 2.0 else 0.5)
                                }
                            })
                        },
                    )
                }

                RouteCard(lookup, from, to, roundTrip)

                GroupedSection(
                    header = "Distance",
                    footer = when {
                        route != null && kmEdited -> "Changed from the ${suggestedKm(route)} km road route."
                        route != null -> "The quickest road route. Change it if they went another way."
                        lookup is Lookup.Failed -> "Couldn't work out the distance just now, so type it in."
                        else -> "Worked out once both places are picked, or type it in."
                    },
                ) {
                    NumberRow(
                        "Kilometres",
                        kmText,
                        onChange = {
                            kmText = it
                            kmEdited = route != null && it != suggestedKm(route)
                        },
                        placeholder = "0.0",
                        unit = "km",
                    )
                    if (route != null && kmEdited) {
                        RowDivider(inset = 16.dp)
                        GroupedRow(
                            "Use road distance",
                            titleColor = MaterialTheme.colorScheme.primary,
                            value = "${suggestedKm(route)} km",
                            onClick = {
                                kmText = suggestedKm(route)
                                kmEdited = false
                            },
                        )
                    }
                }

                val ends = km?.let { time + ManualTrips.durationMillis(it * 1000, route) }
                GroupedSection(
                    header = "When",
                    footer = ends?.let { "Back around ${formatTime(it)}, going by the usual pace on that route." },
                ) {
                    GroupedRow(
                        "Left at",
                        value = "${formatDate(time)}, ${formatTime(time)}",
                        onClick = { showDateTimePicker(context, time) { time = it } },
                        showChevron = true,
                    )
                }

                Column {
                    Text(
                        "WHO WAS DRIVING?",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
                    )
                    SegmentedControl(
                        options = Driver.entries.map { it.label },
                        selected = driver.ordinal,
                        onSelect = { driver = Driver.entries[it] },
                    )
                    Text(
                        when (driver) {
                            Driver.ME -> "Counts towards your weekly totals and the car's fuel economy."
                            Driver.SOMEONE_ELSE -> "Left out of your weekly totals, but its km still count towards the car's fuel economy."
                            Driver.NOT_MY_CAR -> "Wasn't in your car, so it counts towards nothing: not your totals, not fuel economy."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    )
                }

                if (cars.size > 1 && driver != Driver.NOT_MY_CAR) {
                    Column {
                        Text(
                            "CAR",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
                        )
                        CarChoiceChips(cars, selectedId = carId, onSelect = { carId = it })
                    }
                }

                if (!isNew) {
                    GroupedSection {
                        GroupedRow("Delete Trip", titleColor = MaterialTheme.apple.red, onClick = onDelete)
                    }
                }
            }
        }
    }
}

/** One end of the trip: a coloured dot, the label, and the picked place or a prompt. */
@Composable
private fun PlaceRow(label: String, place: Place?, color: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 64.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(30.dp).background(color.copy(alpha = 0.16f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(10.dp).background(color, CircleShape))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                place?.name ?: "Choose a place",
                style = MaterialTheme.typography.bodyLarge,
                color = if (place == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            place?.detail?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The route on a carbon card once it's worked out: its outline, the km and the usual time. */
@Composable
private fun RouteCard(lookup: Lookup, from: Place?, to: Place?, roundTrip: Boolean) {
    if (from == null || to == null || lookup == Lookup.Idle) return
    val onHero = HeroColors.content
    HeroCard(HeroColors.carbon) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(onHero.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                when (lookup) {
                    Lookup.Working -> CircularProgressIndicator(color = onHero, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                    is Lookup.Found -> {
                        val line = remember(lookup.route.geometry) { Polyline.decode(lookup.route.geometry) }
                        if (line.size >= 2) {
                            RouteThumbnail(line, MaterialTheme.apple.racing, Modifier.fillMaxSize())
                        } else {
                            Icon(Icons.Rounded.Place, contentDescription = null, tint = onHero)
                        }
                    }
                    else -> Icon(Icons.Rounded.Place, contentDescription = null, tint = onHero.copy(alpha = 0.6f))
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                when (lookup) {
                    Lookup.Working -> {
                        Text("Finding the route…", style = MaterialTheme.typography.titleMedium, color = onHero)
                        Text("By road, over OpenStreetMap", style = MaterialTheme.typography.bodySmall, color = onHero.copy(alpha = 0.7f))
                    }
                    is Lookup.Found -> {
                        val meters = ManualTrips.routeDistance(lookup.route, roundTrip)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                kmNumber(meters),
                                style = MaterialTheme.typography.displaySmall.tabular(),
                                color = onHero,
                            )
                            Text(
                                " km",
                                style = MaterialTheme.typography.titleMedium,
                                color = onHero.copy(alpha = 0.7f),
                                modifier = Modifier.padding(bottom = 6.dp),
                            )
                        }
                        Text(
                            "About ${formatDuration(lookup.route.durationMillis * if (roundTrip) 2 else 1)} by road" +
                                if (roundTrip) ", there and back" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = onHero.copy(alpha = 0.75f),
                        )
                    }
                    else -> {
                        Text("No route found", style = MaterialTheme.typography.titleMedium, color = onHero)
                        Text(
                            "Check you're online, or type the distance in below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = onHero.copy(alpha = 0.7f),
                        )
                    }
                }
            }
        }
    }
}

/** A search box with results under it as you type, and saved and recent places before you do. */
@Composable
private fun PlaceSearchPane(
    viewModel: MainViewModel,
    suggestions: List<Pair<Place, PlaceKind?>>,
    initial: String,
    onPick: (Place) -> Unit,
) {
    var query by remember { mutableStateOf(initial) }
    var results by remember { mutableStateOf<List<Place>?>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(query) {
        if (query.trim().length < 2) {
            results = emptyList()
            loading = false
            return@LaunchedEffect
        }
        // Waits for a pause in typing, so the search service isn't asked on every letter.
        delay(400)
        loading = true
        results = viewModel.searchPlaces(query)
        loading = false
    }

    Column(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                val style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface)
                if (query.isEmpty()) {
                    Text("Search a place or address", style = style.copy(color = MaterialTheme.apple.tertiaryLabel))
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = style,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            if (loading) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            } else if (query.isNotEmpty()) {
                Icon(
                    Icons.Rounded.Cancel,
                    contentDescription = "Clear",
                    tint = MaterialTheme.apple.tertiaryLabel,
                    modifier = Modifier.size(20.dp).clip(CircleShape).clickable { query = "" },
                )
            }
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 18.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            val found = results
            when {
                query.trim().length < 2 -> if (suggestions.isNotEmpty()) {
                    GroupedSection(header = "Your places") {
                        suggestions.forEachIndexed { index, (place, kind) ->
                            if (index > 0) RowDivider()
                            ResultRow(place, iconFor(kind), if (kind == null) MaterialTheme.apple.indigo else MaterialTheme.apple.blue) { onPick(place) }
                        }
                    }
                }
                found == null -> SearchNote("Couldn't search just now. Check you're online and try again.")
                found.isEmpty() && !loading -> SearchNote("No places found for \"${query.trim()}\".")
                found.isNotEmpty() -> GroupedSection(header = "Results", footer = "Search by OpenStreetMap") {
                    found.forEachIndexed { index, place ->
                        if (index > 0) RowDivider()
                        ResultRow(place, Icons.Rounded.Place, MaterialTheme.colorScheme.primary) { onPick(place) }
                    }
                }
            }
        }
    }
}

private fun iconFor(kind: PlaceKind?): ImageVector = when (kind) {
    PlaceKind.HOME -> Icons.Rounded.Home
    PlaceKind.WORK -> Icons.Rounded.Work
    PlaceKind.OTHER -> Icons.Rounded.Place
    null -> Icons.Rounded.History
}

@Composable
private fun ResultRow(place: Place, icon: ImageVector, color: Color, onClick: () -> Unit) {
    GroupedRow(
        place.name,
        icon = icon,
        iconColor = color,
        subtitle = place.detail,
        onClick = onClick,
    )
}

@Composable
private fun SearchNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
    )
}

/** Accepts a comma or a dot as the decimal separator. */
private fun parseKm(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()

/** Kilometres to one decimal place, as typed into the distance field. */
private fun plainKm(meters: Double): String =
    (Math.round(meters / 100.0) / 10.0).toBigDecimal().stripTrailingZeros().toPlainString()
