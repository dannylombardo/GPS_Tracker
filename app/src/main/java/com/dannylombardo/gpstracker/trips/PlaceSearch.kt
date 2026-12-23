package com.dannylombardo.gpstracker.trips

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Finds places by name in OpenStreetMap through Photon, a free search service made for
 * search-as-you-type that needs no account or key. Only what's typed (and a rough spot to
 * prefer nearby results) is sent.
 */
object PlaceSearch {
    private const val TAG = "PlaceSearch"
    private const val ENDPOINT = "https://photon.komoot.io/api/"

    /** Places matching [query], closest to [near] first when given; null if the lookup failed. */
    suspend fun search(query: String, near: Place? = null, limit: Int = 8): List<Place>? = withContext(Dispatchers.IO) {
        val text = query.trim()
        if (text.length < 2) return@withContext emptyList()
        val connection = URL(url(text, near, limit)).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("User-Agent", Http.USER_AGENT)
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "Photon answered ${connection.responseCode}")
                return@withContext null
            }
            parse(connection.inputStream.bufferedReader().use { it.readText() })
        } catch (e: IOException) {
            Log.w(TAG, "Place search failed", e)
            null
        } catch (e: JSONException) {
            Log.w(TAG, "Place search answer didn't parse", e)
            null
        } finally {
            connection.disconnect()
        }
    }

    internal fun url(query: String, near: Place?, limit: Int): String {
        val bias = near?.let { String.format(Locale.US, "&lat=%.3f&lon=%.3f", it.latitude, it.longitude) }.orEmpty()
        return "$ENDPOINT?q=${URLEncoder.encode(query, "UTF-8")}&limit=$limit$bias"
    }

    /** Photon answers in GeoJSON: one point feature per place, with its address split into parts. */
    internal fun parse(json: String): List<Place> {
        val features = JSONObject(json).optJSONArray("features") ?: return emptyList()
        val places = ArrayList<Place>()
        for (i in 0 until features.length()) {
            val feature = features.optJSONObject(i) ?: continue
            val coordinates = feature.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
            if (coordinates.length() < 2) continue
            val props = feature.optJSONObject("properties") ?: JSONObject()
            fun prop(key: String) = props.optString(key, "").trim().takeIf { it.isNotEmpty() }

            val street = listOfNotNull(prop("housenumber"), prop("street")).joinToString(" ").ifEmpty { null }
            val town = prop("city") ?: prop("town") ?: prop("village") ?: prop("district") ?: prop("county")
            val name = prop("name") ?: street ?: town ?: continue
            val detail = listOfNotNull(
                street.takeIf { it != name },
                town.takeIf { it != name },
                prop("state").takeIf { it != name },
            ).distinct().joinToString(", ").ifEmpty { prop("country") }
            places += Place(name, detail, coordinates.getDouble(1), coordinates.getDouble(0))
        }
        // The same spot can come back twice (a building and its address).
        return places.distinctBy { "${it.name}|${it.detail}" }
    }
}

internal object Http {
    /** Every lookup service asks apps to name themselves and give a way to reach the maker. */
    const val USER_AGENT = "Driven-Android (+https://github.com/dannylombardo/GPS_Tracker)"
}
