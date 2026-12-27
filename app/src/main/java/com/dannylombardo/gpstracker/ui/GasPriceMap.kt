package com.dannylombardo.gpstracker.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dannylombardo.gpstracker.prices.Fuel
import com.dannylombardo.gpstracker.prices.GasPrices
import com.dannylombardo.gpstracker.prices.PriceTier
import com.dannylombardo.gpstracker.prices.Spot
import com.dannylombardo.gpstracker.prices.StationPrice
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import java.util.Locale

/** Price colours on the map: cheap, middle, dear (and grey when the station doesn't sell that fuel). */
private fun PriceTier?.hex(): String = when (this) {
    PriceTier.Cheap -> "#1E8E3E"
    PriceTier.Middle -> "#E37400"
    PriceTier.Dear -> "#D93025"
    null -> "#80868B"
}

/**
 * Every station on the same vector map the drive pages use, each with a dot coloured by how its
 * price compares with the stations around you and its price written above it. Tapping a station
 * picks it ([onSelect] with its id), tapping elsewhere clears the pick ([onSelect] with null).
 */
@Composable
internal fun GasPriceMap(
    stations: List<StationPrice>,
    fuel: Fuel,
    here: Spot?,
    dark: Boolean,
    satellite: Boolean,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    cheapestRequest: Int = 0,
    onNoneInView: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnNone by rememberUpdatedState(onNoneInView)
    val holder = remember { GasMapHolder(context, dark, { currentOnSelect(it) }, { currentOnNone() }) }

    DisposableEffect(lifecycle, holder) {
        val observer = LifecycleEventObserver { _, event -> holder.moveTo(event.targetState) }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            holder.moveTo(Lifecycle.State.DESTROYED)
        }
    }

    AndroidView(
        factory = { holder.view },
        modifier = modifier,
        update = { holder.show(GasMapState(stations, fuel, here, dark, satellite, selectedId, cheapestRequest)) },
    )
}

private data class GasMapState(
    val stations: List<StationPrice>,
    val fuel: Fuel,
    val here: Spot?,
    val dark: Boolean,
    val satellite: Boolean,
    val selectedId: String?,
    /** Goes up by one each time the "cheapest in view" button is tapped. */
    val cheapestRequest: Int = 0,
)

private class GasMapHolder(
    context: Context,
    startDark: Boolean,
    private val onSelect: (String?) -> Unit,
    private val onNoneInView: () -> Unit,
) {
    val view: MapView
    private var map: MapLibreMap? = null
    private var style: Style? = null
    private var styleFile: String? = null
    private var state: GasMapState? = null
    private var drawnStations: Triple<List<StationPrice>, Fuel, Spot?>? = null
    private var drawnHere: Spot? = null
    private var drawnSelected: String? = "\u0000"
    /** 0 = not placed yet, 1 = placed without knowing where you are, 2 = placed on you. */
    private var framed = 0
    private var handledCheapest = 0
    private var mapState = Lifecycle.State.INITIALIZED

    init {
        MapLibre.getInstance(context.applicationContext)
        val options = MapLibreMapOptions.createFromAttributes(context)
            .textureMode(true)
            .attributionEnabled(false)
            .logoEnabled(false)
            .foregroundLoadColor(if (startDark) 0xFF1D2025.toInt() else 0xFFF5F5F2.toInt())
            .compassEnabled(false)
            .rotateGesturesEnabled(false)
            .tiltGesturesEnabled(false)
            .minZoomPreference(4.0)
            .maxZoomPreference(19.0)
        view = MapView(context, options)
        view.onCreate(null)
        mapState = Lifecycle.State.CREATED
        view.getMapAsync { ready ->
            map = ready
            ready.addOnMapClickListener { latLng ->
                val point = ready.projection.toScreenLocation(latLng)
                val slop = 14 * context.resources.displayMetrics.density
                val box = android.graphics.RectF(point.x - slop, point.y - slop, point.x + slop, point.y + slop)
                val hit = ready.queryRenderedFeatures(box, LYR_DOTS, LYR_LABELS).firstOrNull()
                onSelect(hit?.getStringProperty("id"))
                true
            }
            state?.let(::show)
        }
    }

    fun moveTo(target: Lifecycle.State) {
        if (mapState == Lifecycle.State.DESTROYED) return
        while (mapState < target) {
            when (mapState) {
                Lifecycle.State.CREATED -> { view.onStart(); mapState = Lifecycle.State.STARTED }
                Lifecycle.State.STARTED -> { view.onResume(); mapState = Lifecycle.State.RESUMED }
                else -> return
            }
        }
        while (mapState > target) {
            when (mapState) {
                Lifecycle.State.RESUMED -> { view.onPause(); mapState = Lifecycle.State.STARTED }
                Lifecycle.State.STARTED -> { view.onStop(); mapState = Lifecycle.State.CREATED }
                Lifecycle.State.CREATED -> {
                    if (target == Lifecycle.State.DESTROYED) {
                        view.onDestroy()
                        map = null
                        style = null
                        mapState = Lifecycle.State.DESTROYED
                    }
                    return
                }
                else -> return
            }
        }
    }

    fun show(next: GasMapState) {
        state = next
        val map = map ?: return
        val file = when {
            next.satellite -> "satellite"
            next.dark -> "dark"
            else -> "light"
        }
        val darkLook = next.dark || next.satellite
        if (styleFile != file) {
            styleFile = file
            style = null
            drawnStations = null
            drawnHere = null
            drawnSelected = "\u0000"
            map.setStyle(Style.Builder().fromUri("asset://map/$file.json")) { loaded ->
                if (styleFile != file) return@setStyle
                addLayers(loaded, darkLook)
                style = loaded
                state?.let(::show)
            }
            frame(map, next.here)
            return
        }
        val style = style ?: return
        frame(map, next.here)
        val stationsKey = Triple(next.stations, next.fuel, next.here)
        if (drawnStations != stationsKey) {
            drawnStations = stationsKey
            (style.getSource(SRC_STATIONS) as? GeoJsonSource)?.setGeoJson(stationFeatures(next.stations, next.fuel, next.here))
        }
        if (drawnHere != next.here) {
            drawnHere = next.here
            (style.getSource(SRC_HERE) as? GeoJsonSource)?.setGeoJson(
                next.here?.let {
                    String.format(
                        Locale.US,
                        """{"type":"FeatureCollection","features":[{"type":"Feature","geometry":{"type":"Point","coordinates":[%.6f,%.6f]},"properties":{}}]}""",
                        it.longitude, it.latitude,
                    )
                } ?: EMPTY,
            )
        }
        if (next.cheapestRequest != handledCheapest) {
            handledCheapest = next.cheapestRequest
            if (next.cheapestRequest > 0) pickCheapestInView(map, next)
        }
        if (drawnSelected != next.selectedId) {
            drawnSelected = next.selectedId
            (style.getLayer(LYR_SELECTED) as? CircleLayer)?.setFilter(
                Expression.eq(Expression.get("id"), Expression.literal(next.selectedId ?: "")),
            )
            next.selectedId?.let { id ->
                next.stations.firstOrNull { it.id == id }?.let { s ->
                    val where = LatLng(s.latitude, s.longitude)
                    if (view.width > 0 && where !in map.projection.visibleRegion.latLngBounds) {
                        map.animateCamera(CameraUpdateFactory.newLatLng(where), 300)
                    }
                }
            }
        }
    }

    /** Picks the cheapest station on screen for the shown fuel and centres the map on it. */
    private fun pickCheapestInView(map: MapLibreMap, state: GasMapState) {
        val box = map.projection.visibleRegion.latLngBounds
        val best = GasPrices.cheapestIn(
            state.stations, state.fuel,
            south = box.latitudeSouth, west = box.longitudeWest,
            north = box.latitudeNorth, east = box.longitudeEast,
        )
        if (best == null) {
            onNoneInView()
            return
        }
        // Already on screen, so the selection step won't pan; centre it so its card doesn't cover it.
        map.animateCamera(CameraUpdateFactory.newLatLng(LatLng(best.latitude, best.longitude)), 400)
        onSelect(best.id)
    }

    /** Starts on you (or on Montreal when we don't know where you are). */
    private fun frame(map: MapLibreMap, here: Spot?) {
        val want = if (here != null) 2 else 1
        if (framed >= want) return
        framed = want
        val target = here?.let { LatLng(it.latitude, it.longitude) } ?: LatLng(45.5019, -73.5674)
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(target, if (here != null) 12.5 else 10.0))
    }

    private fun addLayers(style: Style, dark: Boolean) {
        style.addSource(GeoJsonSource(SRC_STATIONS, EMPTY))
        style.addSource(GeoJsonSource(SRC_HERE, EMPTY))

        val halo = CircleLayer(LYR_HERE_HALO, SRC_HERE).withProperties(
            PropertyFactory.circleRadius(16f),
            PropertyFactory.circleColor("#1A73E8"),
            PropertyFactory.circleOpacity(0.18f),
        )
        val hereDot = CircleLayer(LYR_HERE, SRC_HERE).withProperties(
            PropertyFactory.circleRadius(7f),
            PropertyFactory.circleColor("#1A73E8"),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
            PropertyFactory.circleStrokeWidth(2.5f),
        )
        val selected = CircleLayer(LYR_SELECTED, SRC_STATIONS).withProperties(
            PropertyFactory.circleRadius(13f),
            PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
            PropertyFactory.circleOpacity(0.3f),
            PropertyFactory.circleStrokeColor(Expression.toColor(Expression.get("color"))),
            PropertyFactory.circleStrokeWidth(2f),
        ).apply { setFilter(Expression.eq(Expression.get("id"), Expression.literal(""))) }
        val dots = CircleLayer(LYR_DOTS, SRC_STATIONS).withProperties(
            PropertyFactory.circleRadius(
                Expression.interpolate(
                    Expression.linear(), Expression.zoom(),
                    Expression.stop(6, 2.5f),
                    Expression.stop(11, 4.5f),
                    Expression.stop(15, 7f),
                ),
            ),
            PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
            PropertyFactory.circleStrokeColor(if (dark) "#202124" else "#FFFFFF"),
            PropertyFactory.circleStrokeWidth(1.5f),
        )
        val labels = SymbolLayer(LYR_LABELS, SRC_STATIONS).withProperties(
            PropertyFactory.textField(Expression.get("label")),
            PropertyFactory.textFont(arrayOf("Noto Sans Bold")),
            PropertyFactory.textSize(
                Expression.interpolate(
                    Expression.linear(), Expression.zoom(),
                    Expression.stop(10, 11f),
                    Expression.stop(15, 14f),
                ),
            ),
            PropertyFactory.textAnchor(Property.TEXT_ANCHOR_BOTTOM),
            PropertyFactory.textOffset(arrayOf(0f, -0.6f)),
            PropertyFactory.textColor(Expression.toColor(Expression.get("color"))),
            PropertyFactory.textHaloColor(if (dark) "#202124" else "#FFFFFF"),
            PropertyFactory.textHaloWidth(2f),
            PropertyFactory.textHaloBlur(0.5f),
            // Cheaper stations win when labels would overlap.
            PropertyFactory.symbolSortKey(Expression.get("sort")),
        ).apply { minZoom = 9.5f }

        style.addLayer(halo)
        style.addLayer(hereDot)
        style.addLayer(selected)
        style.addLayer(dots)
        style.addLayer(labels)
    }

    private fun stationFeatures(stations: List<StationPrice>, fuel: Fuel, here: Spot?): String {
        // Colours compare each price with the stations within 25 km of you (or all of Quebec).
        val around = if (here != null) GasPrices.nearby(stations, here.latitude, here.longitude, 25_000.0).map { it.station } else stations
        val tiers = GasPrices.tiers(around.mapNotNull { it.price(fuel) }.ifEmpty { stations.mapNotNull { it.price(fuel) } })
        val sb = StringBuilder(stations.size * 160)
        sb.append("""{"type":"FeatureCollection","features":[""")
        stations.forEachIndexed { i, s ->
            if (i > 0) sb.append(',')
            val price = s.price(fuel)
            val color = tiers?.let { t -> price?.let { t.tierOf(it) } }.hex()
            sb.append(
                String.format(
                    Locale.US,
                    """{"type":"Feature","geometry":{"type":"Point","coordinates":[%.6f,%.6f]},"properties":{"id":%s,"label":%s,"color":"%s","sort":%.1f}}""",
                    s.longitude, s.latitude,
                    JSONObject.quote(s.id),
                    JSONObject.quote(price?.let { String.format(Locale.US, "%.1f", it) } ?: ""),
                    color,
                    price ?: 999.0,
                ),
            )
        }
        sb.append("]}")
        return sb.toString()
    }

    private companion object {
        const val EMPTY = """{"type":"FeatureCollection","features":[]}"""
        const val SRC_STATIONS = "gas-stations"
        const val SRC_HERE = "gas-here"
        const val LYR_DOTS = "gas-dots"
        const val LYR_LABELS = "gas-labels"
        const val LYR_SELECTED = "gas-selected"
        const val LYR_HERE = "gas-here-dot"
        const val LYR_HERE_HALO = "gas-here-halo"
    }
}
