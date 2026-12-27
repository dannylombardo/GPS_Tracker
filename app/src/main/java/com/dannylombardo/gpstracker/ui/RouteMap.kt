package com.dannylombardo.gpstracker.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dannylombardo.gpstracker.data.SpeedBand
import com.dannylombardo.gpstracker.ui.theme.RouteColors
import com.dannylombardo.gpstracker.ui.theme.SpeedColors
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.ImageContent
import org.maplibre.android.maps.ImageStretches
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.PropertyValue
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import java.util.Locale

/** A piece of the route drawn in one colour. */
internal data class ColoredStretch(val color: Color, val points: List<LatLon>)

/** A spot on the route to point out, like where the car was at a moment picked on the slider. */
internal data class MapMarker(val position: LatLon, val color: Color, val label: String)

internal fun SpeedBand.color(): Color = when (this) {
    SpeedBand.CRAWLING -> SpeedColors.crawling
    SpeedBand.SLOW -> SpeedColors.slow
    SpeedBand.FAST -> SpeedColors.fast
    SpeedBand.FASTEST -> SpeedColors.fastest
}

/** Who to credit under the map: OpenFreeMap serves the tiles, made from OpenStreetMap data. */
internal const val MAP_ATTRIBUTION = "© OpenFreeMap © OpenMapTiles © OpenStreetMap"

/** Satellite photos come from Esri World Imagery; the names on top are still OpenStreetMap's. */
internal const val SATELLITE_ATTRIBUTION = "Esri, Maxar, Earthstar Geographics © OpenStreetMap"

/**
 * The drive's route on a vector map (MapLibre with OpenFreeMap tiles, no account or key),
 * styled in a soft Google-Maps-like palette with a light and a dark version. Being vector,
 * roads and labels stay sharp at any zoom and screen density.
 *
 * With [stretches] the line is drawn in their colours (speed), otherwise in [routeColor].
 * The line has a casing and a soft shadow, the start and end get dots, and [marker] shows
 * a dot with a speed bubble. It pans and zooms; to keep a small preview still, cover it
 * with something that takes the touches. [satellite] swaps the drawn map for satellite
 * photos (Esri World Imagery, no key) with street and place names on top.
 */
@Composable
internal fun RouteMap(
    points: List<LatLon>,
    routeColor: Color,
    dark: Boolean,
    modifier: Modifier = Modifier,
    stretches: List<ColoredStretch>? = null,
    marker: MapMarker? = null,
    fullScreen: Boolean = false,
    satellite: Boolean = false,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    // Full screen, the route must clear the status bar, the close button and legend at the
    // top, and the slider card at the bottom.
    val topInset = if (fullScreen) WindowInsets.statusBars.getTop(density) + with(density) { 56.dp.roundToPx() } else 0
    val bottomInset = if (fullScreen) WindowInsets.navigationBars.getBottom(density) + with(density) { 120.dp.roundToPx() } else 0
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val holder = remember { RouteMapHolder(context, dark) }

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
        update = {
            holder.show(
                RouteMapState(
                    points = points,
                    stretches = stretches ?: listOf(ColoredStretch(routeColor, points)),
                    marker = marker,
                    dark = dark,
                    satellite = satellite,
                    topInset = topInset,
                    bottomInset = bottomInset,
                ),
            )
        },
    )
}

private data class RouteMapState(
    val points: List<LatLon>,
    val stretches: List<ColoredStretch>,
    val marker: MapMarker?,
    val dark: Boolean,
    val satellite: Boolean = false,
    val topInset: Int = 0,
    val bottomInset: Int = 0,
)

/**
 * Owns the MapView, walks it through its lifecycle, and keeps the map's style, route and
 * marker in step with the latest [RouteMapState] (the style loads asynchronously, so the
 * newest state is applied whenever it is ready).
 */
private class RouteMapHolder(context: Context, startDark: Boolean) {
    private val density = context.resources.displayMetrics.density
    val view: MapView

    private var map: MapLibreMap? = null
    private var style: Style? = null
    private var styleFile: String? = null
    private var state: RouteMapState? = null
    private var drawnRoute: Pair<List<LatLon>, List<ColoredStretch>>? = null
    private var drawnMarker: MapMarker? = null
    private var framedPoints: List<LatLon>? = null
    private var mapState = Lifecycle.State.INITIALIZED

    init {
        MapLibre.getInstance(context.applicationContext)
        val options = MapLibreMapOptions.createFromAttributes(context)
            // A TextureView, so the map clips to rounded corners and animates with the page.
            .textureMode(true)
            .attributionEnabled(false)
            .logoEnabled(false)
            // Land colour of the style, so there is no white flash before tiles arrive.
            .foregroundLoadColor(if (startDark) 0xFF1D2025.toInt() else 0xFFF5F5F2.toInt())
            .compassEnabled(false)
            .rotateGesturesEnabled(false)
            .tiltGesturesEnabled(false)
            .minZoomPreference(3.0)
            .maxZoomPreference(19.0)
        view = MapView(context, options)
        view.onCreate(null)
        mapState = Lifecycle.State.CREATED
        view.getMapAsync { ready ->
            map = ready
            state?.let(::show)
        }
    }

    /** Steps the MapView up or down to [target], one lifecycle call at a time. */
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

    fun show(next: RouteMapState) {
        state = next
        val map = map ?: return
        val file = when {
            next.satellite -> "satellite"
            next.dark -> "dark"
            else -> "light"
        }
        // Photos are dark and busy, so the route and shields use their dark-map look on them.
        val darkLook = next.dark || next.satellite
        if (styleFile != file) {
            styleFile = file
            style = null
            drawnRoute = null
            drawnMarker = null
            val (shield, stretchX, stretchY, content) = shieldImage(darkLook)
            val builder = Style.Builder()
                .fromUri("asset://map/$file.json")
                .withImage(IMG_SHIELD, shield, stretchX, stretchY, content)
            map.setStyle(builder) { loaded ->
                if (styleFile != file) return@setStyle
                addRouteLayers(loaded, darkLook)
                style = loaded
                state?.let(::show)
            }
            return
        }
        val style = style ?: return
        if (drawnRoute != next.points to next.stretches) {
            drawnRoute = next.points to next.stretches
            (style.getSource(SRC_ROUTE) as? GeoJsonSource)?.setGeoJson(lineFeatures(listOf(ColoredStretch(Color.Black, next.points))))
            (style.getSource(SRC_SPEED) as? GeoJsonSource)?.setGeoJson(lineFeatures(next.stretches))
            (style.getSource(SRC_ENDS) as? GeoJsonSource)?.setGeoJson(endFeatures(next.points))
        }
        if (framedPoints != next.points) {
            framedPoints = next.points
            frame(map, next.points, next.topInset, next.bottomInset)
        }
        if (drawnMarker != next.marker) {
            drawnMarker = next.marker
            showMarker(map, style, next.marker, darkLook)
        }
    }

    private fun addRouteLayers(style: Style, dark: Boolean) {
        val empty = """{"type":"FeatureCollection","features":[]}"""
        style.addSource(GeoJsonSource(SRC_ROUTE, empty))
        style.addSource(GeoJsonSource(SRC_SPEED, empty))
        style.addSource(GeoJsonSource(SRC_ENDS, empty))
        style.addSource(GeoJsonSource(SRC_MARKER, empty))

        // Widths in dp, growing a little as you zoom in, like a navigation route.
        fun width(scale: Float) = Expression.interpolate(
            Expression.exponential(1.4f), Expression.zoom(),
            Expression.stop(8, 3.0f * scale),
            Expression.stop(13, 4.5f * scale),
            Expression.stop(16, 6.5f * scale),
            Expression.stop(19, 11f * scale),
        )
        val round = arrayOf<PropertyValue<*>>(
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        )
        // Below the place names, so town and street labels stay readable over the route.
        val below = style.layers.firstOrNull { it.id.startsWith("highway-name") || it.id.startsWith("label_") }?.id

        val shadow = LineLayer(LYR_SHADOW, SRC_ROUTE).withProperties(
            *round,
            PropertyFactory.lineColor(if (dark) "#000000" else "#3C4043"),
            PropertyFactory.lineOpacity(if (dark) 0.55f else 0.22f),
            PropertyFactory.lineWidth(width(2.3f)),
            PropertyFactory.lineBlur(width(0.9f)),
            PropertyFactory.lineTranslate(arrayOf(0f, 1.5f)),
        )
        val casing = LineLayer(LYR_CASING, SRC_ROUTE).withProperties(
            *round,
            PropertyFactory.lineColor(if (dark) "#E8EAED" else "#FFFFFF"),
            PropertyFactory.lineWidth(width(1.75f)),
        )
        val speed = LineLayer(LYR_SPEED, SRC_SPEED).withProperties(
            *round,
            PropertyFactory.lineColor(Expression.toColor(Expression.get("color"))),
            PropertyFactory.lineWidth(width(1f)),
        )
        val endRing = CircleLayer(LYR_ENDS, SRC_ENDS).withProperties(
            PropertyFactory.circleRadius(7f),
            PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
            PropertyFactory.circleStrokeWidth(3f),
            PropertyFactory.circlePitchAlignment(Property.CIRCLE_PITCH_ALIGNMENT_MAP),
        )
        val endShadow = CircleLayer(LYR_ENDS_SHADOW, SRC_ENDS).withProperties(
            PropertyFactory.circleRadius(11f),
            PropertyFactory.circleColor("#000000"),
            PropertyFactory.circleOpacity(if (dark) 0.5f else 0.25f),
            PropertyFactory.circleBlur(0.8f),
            PropertyFactory.circleTranslate(arrayOf(0f, 1.5f)),
        )
        val markerPin = SymbolLayer(LYR_MARKER, SRC_MARKER).withProperties(
            PropertyFactory.iconImage(IMG_MARKER),
            PropertyFactory.iconAnchor(Property.ICON_ANCHOR_CENTER),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        )

        for (layer in listOf(shadow, casing, speed, endShadow, endRing)) {
            if (below != null) style.addLayerBelow(layer, below) else style.addLayer(layer)
        }
        // The picked spot sits on top of everything, labels included.
        style.addLayer(markerPin)
    }

    private fun showMarker(map: MapLibreMap, style: Style, marker: MapMarker?, dark: Boolean) {
        val source = style.getSource(SRC_MARKER) as? GeoJsonSource ?: return
        if (marker == null) {
            source.setGeoJson("""{"type":"FeatureCollection","features":[]}""")
            return
        }
        style.addImage(IMG_MARKER, markerBitmap(marker, dark))
        source.setGeoJson(pointJson(marker.position))
        // Pans a zoomed-in map so the marker doesn't slide off the edge.
        val where = LatLng(marker.position.latitude, marker.position.longitude)
        val visible = map.projection.visibleRegion.latLngBounds
        if (view.width > 0 && where !in visible) map.animateCamera(CameraUpdateFactory.newLatLng(where), 300)
    }

    /**
     * The slider's pin: a bubble with the speed above a dot in its speed colour,
     * drawn at the screen's density so it is as sharp as the map. The dot sits at
     * the bitmap's centre, which the layer anchors on the route.
     */
    private fun markerBitmap(marker: MapMarker, dark: Boolean): Bitmap {
        val d = density
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) 0xFF202124.toInt() else android.graphics.Color.WHITE
            textSize = 13f * d
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val padX = 10f * d
        val bubbleH = 26f * d
        val gap = 6f * d
        val dotR = 8f * d
        val ringR = 11f * d
        val shadowPad = 3f * d
        val bubbleW = text.measureText(marker.label) + padX * 2
        val w = maxOf(bubbleW, ringR * 2) + shadowPad * 2
        val h = bubbleH + gap + ringR * 2 + shadowPad * 2
        val bitmap = Bitmap.createBitmap(w.toInt() + 1, h.toInt() + 1, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = bitmap.width / 2f

        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.TRANSPARENT
            setShadowLayer(3f * d, 0f, 1f * d, android.graphics.Color.argb(if (dark) 140 else 80, 0, 0, 0))
        }
        val bubble = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) 0xFFF1F3F4.toInt() else 0xFF202124.toInt()
        }
        val rect = RectF(cx - bubbleW / 2, shadowPad, cx + bubbleW / 2, shadowPad + bubbleH)
        shadow.color = bubble.color
        canvas.drawRoundRect(rect, bubbleH / 2, bubbleH / 2, shadow)
        canvas.drawRoundRect(rect, bubbleH / 2, bubbleH / 2, bubble)
        val baseline = rect.centerY() - (text.descent() + text.ascent()) / 2
        canvas.drawText(marker.label, cx, baseline, text)

        val cy = rect.bottom + gap + ringR
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
        shadow.color = android.graphics.Color.WHITE
        canvas.drawCircle(cx, cy, ringR, shadow)
        canvas.drawCircle(cx, cy, ringR, ring)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = marker.color.toArgb() }
        canvas.drawCircle(cx, cy, dotR, fill)

        // Shift so the dot's centre, not the bitmap's bottom edge, lands on the route.
        val anchored = Bitmap.createBitmap(bitmap.width, (cy * 2).toInt() + 1, Bitmap.Config.ARGB_8888)
        Canvas(anchored).drawBitmap(bitmap, 0f, 0f, null)
        bitmap.recycle()
        return anchored
    }

    /**
     * The pill behind highway numbers: a rounded rectangle with a thin edge, white on the
     * light map and grey on the dark one. Its middle stretches to fit the number.
     */
    private fun shieldImage(dark: Boolean): ShieldImage {
        val d = density
        val radius = 4f * d
        val size = (radius * 2 + 4 * d).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val edge = d
        val rect = RectF(edge / 2, edge / 2, size - edge / 2, size - edge / 2)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dark) 0xFF3C4043.toInt() else android.graphics.Color.WHITE }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = edge
            color = if (dark) 0xFF5F6368.toInt() else 0xFFBDC1C6.toInt()
        }
        canvas.drawRoundRect(rect, radius, radius, fill)
        canvas.drawRoundRect(rect, radius, radius, stroke)
        val middle = listOf(ImageStretches(radius + 1, size - radius - 1))
        return ShieldImage(bitmap, middle, middle, ImageContent(radius, radius / 2, size - radius, size - radius / 2))
    }

    private data class ShieldImage(
        val bitmap: Bitmap,
        val stretchX: List<ImageStretches>,
        val stretchY: List<ImageStretches>,
        val content: ImageContent,
    )

    private fun frame(map: MapLibreMap, points: List<LatLon>, topInset: Int, bottomInset: Int) {
        if (points.isEmpty()) return
        if (view.width == 0 || view.height == 0) {
            view.addOnLayoutChangeListener(object : android.view.View.OnLayoutChangeListener {
                override fun onLayoutChange(v: android.view.View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int) {
                    if (r - l == 0 || b - t == 0) return
                    v.removeOnLayoutChangeListener(this)
                    frame(map, points, topInset, bottomInset)
                }
            })
            return
        }
        var north = -90.0
        var south = 90.0
        var east = -180.0
        var west = 180.0
        for (p in points) {
            north = maxOf(north, p.latitude)
            south = minOf(south, p.latitude)
            east = maxOf(east, p.longitude)
            west = minOf(west, p.longitude)
        }
        // A drive around the block would otherwise zoom in to individual houses.
        val minSpan = 0.004
        if (north - south < minSpan && east - west < minSpan) {
            val lat = (north + south) / 2
            val lon = (east + west) / 2
            north = lat + minSpan / 2
            south = lat - minSpan / 2
            east = lon + minSpan / 2
            west = lon - minSpan / 2
        }
        val bounds = LatLngBounds.from(north, east, south, west)
        val pad = (40 * density).toInt()
        // Extra room at the top for the speed bubble and the legend.
        map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, pad, (pad * 1.4f).toInt() + topInset, pad, pad + bottomInset))
    }

    private companion object {
        const val SRC_ROUTE = "drive-route"
        const val SRC_SPEED = "drive-speed"
        const val SRC_ENDS = "drive-ends"
        const val SRC_MARKER = "drive-marker"
        const val LYR_SHADOW = "drive-route-shadow"
        const val LYR_CASING = "drive-route-casing"
        const val LYR_SPEED = "drive-route-speed"
        const val LYR_ENDS = "drive-ends"
        const val LYR_ENDS_SHADOW = "drive-ends-shadow"
        const val LYR_MARKER = "drive-marker"
        const val IMG_MARKER = "drive-marker-pin"
        /** Named in the map styles' highway number layers (tools/map-style/make_styles.py). */
        const val IMG_SHIELD = "road-shield"
    }
}

private fun coord(p: LatLon) = String.format(Locale.US, "[%.6f,%.6f]", p.longitude, p.latitude)

private fun hex(color: Color) = String.format(Locale.US, "#%06X", color.toArgb() and 0xFFFFFF)

/** One LineString feature per stretch, each carrying its colour. */
private fun lineFeatures(stretches: List<ColoredStretch>): String =
    stretches.filter { it.points.size >= 2 }.joinToString(
        prefix = """{"type":"FeatureCollection","features":[""",
        postfix = "]}",
    ) { s ->
        """{"type":"Feature","properties":{"color":"${hex(s.color)}"},""" +
            """"geometry":{"type":"LineString","coordinates":[${s.points.joinToString(",") { coord(it) }}]}}"""
    }

/** A green dot where the drive started and a red one where it ended. */
private fun endFeatures(points: List<LatLon>): String {
    if (points.isEmpty()) return """{"type":"FeatureCollection","features":[]}"""
    fun dot(p: LatLon, color: Color) =
        """{"type":"Feature","properties":{"color":"${hex(color)}"},"geometry":{"type":"Point","coordinates":${coord(p)}}}"""
    return """{"type":"FeatureCollection","features":[${dot(points.first(), RouteColors.start)},${dot(points.last(), RouteColors.end)}]}"""
}

private fun pointJson(p: LatLon) =
    """{"type":"Feature","properties":{},"geometry":{"type":"Point","coordinates":${coord(p)}}}"""

/**
 * Whether drive maps show satellite photos instead of the drawn map. Remembered between
 * drives and app launches, and shared by the small and the full screen map so flipping one
 * flips both.
 */
internal object MapTypePrefs {
    private const val FILE = "map"
    private const val KEY_SATELLITE = "satellite"
    private var current: MutableState<Boolean>? = null

    private fun state(context: Context): MutableState<Boolean> = current ?: mutableStateOf(
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_SATELLITE, false),
    ).also { current = it }

    @Composable
    fun satellite(): Boolean = state(LocalContext.current.applicationContext).value

    fun setSatellite(context: Context, on: Boolean) {
        state(context.applicationContext).value = on
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putBoolean(KEY_SATELLITE, on) }
    }
}
