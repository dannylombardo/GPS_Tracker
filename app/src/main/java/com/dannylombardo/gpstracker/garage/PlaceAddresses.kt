package com.dannylombardo.gpstracker.garage

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.dannylombardo.gpstracker.trips.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** What a spot is called on the map: a shop or building name, or a street address, plus its town. */
data class PlaceAddress(
    val latitude: Double,
    val longitude: Double,
    /** "Costco" or "123 Bank Street". */
    val title: String,
    /** The street under a business name, and the town: "Bank Street, Ottawa". */
    val detail: String?,
    /** Just the street address ("123 Bank Street"), when there is one. */
    val street: String?,
)

/**
 * Turns a regular place's location into an address through Photon's reverse lookup (OpenStreetMap
 * data, no account or key; the same service the trip search uses). Only the place's location is
 * sent, once per place: answers are kept on the phone.
 */
object PlaceAddresses {
    private const val TAG = "PlaceAddresses"
    private const val ENDPOINT = "https://photon.komoot.io/reverse"
    private const val FILE = "place_addresses"
    private const val KEY = "cache"

    /** A kept address still fits a place whose middle has moved less than this. */
    const val REUSE_M = 120.0

    /** The address for a spot, or null when the lookup failed or found nothing. */
    suspend fun lookUp(latitude: Double, longitude: Double): PlaceAddress? = withContext(Dispatchers.IO) {
        val url = String.format(Locale.US, "%s?lat=%.5f&lon=%.5f&limit=1", ENDPOINT, latitude, longitude)
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("User-Agent", Http.USER_AGENT)
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "Photon answered ${connection.responseCode}")
                return@withContext null
            }
            parse(connection.inputStream.bufferedReader().use { it.readText() }, latitude, longitude)
        } catch (e: IOException) {
            Log.w(TAG, "Address lookup failed", e)
            null
        } catch (e: JSONException) {
            Log.w(TAG, "Address answer didn't parse", e)
            null
        } finally {
            connection.disconnect()
        }
    }

    /** Photon's GeoJSON answer as an address for the asked spot. */
    internal fun parse(json: String, latitude: Double, longitude: Double): PlaceAddress? {
        val props = JSONObject(json).optJSONArray("features")?.optJSONObject(0)?.optJSONObject("properties") ?: return null
        fun prop(key: String) = props.optString(key, "").trim().takeIf { it.isNotEmpty() }

        val street = when {
            prop("street") != null -> listOfNotNull(prop("housenumber"), prop("street")).joinToString(" ")
            else -> null
        }
        val town = prop("city") ?: prop("town") ?: prop("village") ?: prop("district") ?: prop("county")
        // A house or a road segment can carry its own street name as "name"; only real names count.
        val name = prop("name")?.takeIf { it != prop("street") && it != town && props.optString("osm_key") != "highway" }
        val title = name ?: street ?: town?.let { "Near $it" } ?: return null
        val detail = listOfNotNull(
            street.takeIf { name != null },
            town.takeIf { name != null || street != null },
        ).joinToString(", ").ifEmpty { prop("state") }
        return PlaceAddress(latitude, longitude, title, detail, street)
    }

    /** The kept address closest to a spot, if one is near enough. */
    fun nearest(cache: List<PlaceAddress>, latitude: Double, longitude: Double): PlaceAddress? =
        cache.minByOrNull { DriveAnalysis.metersBetween(it.latitude, it.longitude, latitude, longitude) }
            ?.takeIf { DriveAnalysis.metersBetween(it.latitude, it.longitude, latitude, longitude) <= REUSE_M }

    fun load(context: Context): List<PlaceAddress> {
        val text = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null) ?: return emptyList()
        return try {
            decode(text)
        } catch (e: JSONException) {
            emptyList()
        }
    }

    fun save(context: Context, list: List<PlaceAddress>) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putString(KEY, encode(list)) }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { remove(KEY) }
    }

    internal fun encode(list: List<PlaceAddress>): String = JSONArray().apply {
        list.forEach { a ->
            put(
                JSONObject()
                    .put("lat", a.latitude).put("lon", a.longitude).put("title", a.title)
                    .put("detail", a.detail ?: JSONObject.NULL).put("street", a.street ?: JSONObject.NULL),
            )
        }
    }.toString()

    internal fun decode(text: String): List<PlaceAddress> {
        val array = JSONArray(text)
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            fun str(key: String) = if (o.isNull(key)) null else o.optString(key).takeIf { it.isNotEmpty() }
            PlaceAddress(o.getDouble("lat"), o.getDouble("lon"), str("title") ?: return@mapNotNull null, str("detail"), str("street"))
        }
    }
}
