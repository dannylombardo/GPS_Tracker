package com.dannylombardo.gpstracker.tracking

import android.util.Log
import com.dannylombardo.gpstracker.tracking.TripDistanceTracker.Companion.distanceBetween
import com.dannylombardo.gpstracker.trips.Http
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class GasStation(val name: String?, val latitude: Double, val longitude: Double)

/** A stop that happened at a gas station. */
data class StationVisit(val stop: Stop, val station: GasStation)

/**
 * Looks up gas stations in OpenStreetMap through Photon's reverse lookup (komoot's public
 * instance, the same service the trip search and place addresses use; no account or key).
 * Only the stop coordinates are sent, once per drive, one small request per stop with the
 * drive's end first. (The public Overpass server used before doesn't allow use by apps.)
 */
object GasStations {
    private const val TAG = "GasStations"
    private const val ENDPOINT = "https://photon.komoot.io/reverse"

    /** How far from a station's mapped point the car can be parked and still count as being there. */
    const val MATCH_RADIUS_METERS = 80.0

    /** Stations nearer than this to a stop come back from each lookup (a bit wider than the match). */
    private const val SEARCH_RADIUS_KM = 0.15

    /**
     * Stations near the stops, or null if every lookup failed. Asks about the drive's end first
     * and stops early once a station is right there, since that's where fill-ups usually happen.
     */
    fun fetchNear(stops: List<Stop>): List<GasStation>? {
        if (stops.isEmpty()) return emptyList()
        val found = mutableListOf<GasStation>()
        var anyAnswered = false
        for (stop in stops.sortedByDescending { it.isDriveEnd }) {
            val stations = fetchAround(stop) ?: continue
            anyAnswered = true
            found += stations
            if (stop.isDriveEnd && match(listOf(stop), stations) != null) break
        }
        return if (anyAnswered) found.distinct() else null
    }

    private fun fetchAround(stop: Stop): List<GasStation>? {
        val connection = URL(url(stop)).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("User-Agent", Http.USER_AGENT)
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "Photon answered ${connection.responseCode}")
                return null
            }
            parse(connection.inputStream.bufferedReader().use { it.readText() })
        } catch (e: IOException) {
            Log.w(TAG, "Gas station lookup failed", e)
            null
        } catch (e: JSONException) {
            Log.w(TAG, "Gas station answer didn't parse", e)
            null
        } finally {
            connection.disconnect()
        }
    }

    /** Photon reverse lookup for the closest few fuel stations around one stop. */
    internal fun url(stop: Stop): String = String.format(
        Locale.US,
        "%s?lat=%.6f&lon=%.6f&radius=%.2f&limit=5&osm_tag=amenity:fuel",
        ENDPOINT,
        stop.latitude,
        stop.longitude,
        SEARCH_RADIUS_KM,
    )

    /** Photon's GeoJSON answer as stations (station outlines come back as their centre point). */
    internal fun parse(json: String): List<GasStation> {
        val features = JSONObject(json).optJSONArray("features") ?: return emptyList()
        return (0 until features.length()).mapNotNull { i ->
            val feature = features.optJSONObject(i) ?: return@mapNotNull null
            val coordinates = feature.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return@mapNotNull null
            if (coordinates.length() < 2) return@mapNotNull null
            val props = feature.optJSONObject("properties") ?: JSONObject()
            // The filter asks for fuel stations only, but don't trust it blindly.
            if (props.has("osm_value") && props.optString("osm_value") != "fuel") return@mapNotNull null
            val name = props.optString("name", "").trim().takeIf { it.isNotEmpty() }
            GasStation(name, coordinates.getDouble(1), coordinates.getDouble(0))
        }
    }

    /**
     * The stop that was at a gas station, if any. When several were, the drive's end
     * wins (that's where the fill-up usually ends a drive), then the closest match.
     */
    fun match(stops: List<Stop>, stations: List<GasStation>): StationVisit? =
        stops.flatMap { stop ->
            stations.map { station ->
                Triple(stop, station, distanceBetween(stop.toFix(), Fix(station.latitude, station.longitude, 0)))
            }
        }
            .filter { it.third <= MATCH_RADIUS_METERS }
            .minWithOrNull(compareBy({ !it.first.isDriveEnd }, { it.third }))
            ?.let { StationVisit(it.first, it.second) }

    private fun Stop.toFix() = Fix(latitude, longitude, timeMillis)
}
