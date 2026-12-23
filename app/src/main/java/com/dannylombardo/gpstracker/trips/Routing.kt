package com.dannylombardo.gpstracker.trips

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** The driving route between two places: how far, roughly how long, and the line it takes. */
data class PlannedRoute(
    val distanceMeters: Double,
    val durationMillis: Long,
    /** The route as an encoded polyline, see [Polyline]. */
    val geometry: String,
)

/**
 * Works out the driving distance between two places with FOSSGIS's public OSRM server
 * (routing.openstreetmap.de, the one openstreetmap.org's own directions use), which routes over
 * OpenStreetMap roads and needs no account or key. Its rules: a real User-Agent, at most one
 * request a second (we send one per trip you plan), and credit to OpenStreetMap where the route
 * is shown. The OSRM project's own demo server isn't meant for apps.
 */
object Routing {
    private const val TAG = "Routing"
    private const val ENDPOINT = "https://routing.openstreetmap.de/routed-car/route/v1/driving/"

    /** The quickest road route from [from] to [to]; null if there's none or the lookup failed. */
    suspend fun route(from: Place, to: Place): PlannedRoute? = withContext(Dispatchers.IO) {
        val connection = URL(url(from, to)).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", Http.USER_AGENT)
            val code = connection.responseCode
            // OSRM answers 400 with a JSON reason when there's no route; that's not worth reading.
            if (code != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "OSRM answered $code")
                return@withContext null
            }
            parse(connection.inputStream.bufferedReader().use { it.readText() })
        } catch (e: IOException) {
            Log.w(TAG, "Route lookup failed", e)
            null
        } catch (e: JSONException) {
            Log.w(TAG, "Route answer didn't parse", e)
            null
        } finally {
            connection.disconnect()
        }
    }

    internal fun url(from: Place, to: Place): String =
        ENDPOINT + String.format(
            Locale.US,
            "%.6f,%.6f;%.6f,%.6f",
            from.longitude,
            from.latitude,
            to.longitude,
            to.latitude,
        ) + "?overview=simplified&geometries=polyline&alternatives=false&steps=false"

    internal fun parse(json: String): PlannedRoute? {
        val root = JSONObject(json)
        if (root.optString("code") != "Ok") return null
        val route = root.optJSONArray("routes")?.optJSONObject(0) ?: return null
        val distance = route.optDouble("distance", Double.NaN)
        if (distance.isNaN()) return null
        return PlannedRoute(
            distanceMeters = distance,
            durationMillis = (route.optDouble("duration", 0.0) * 1000).toLong(),
            geometry = route.optString("geometry", ""),
        )
    }
}
