package com.dannylombardo.gpstracker.prices

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import com.dannylombardo.gpstracker.tracking.Permissions
import com.dannylombardo.gpstracker.trips.Http
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONException
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Where you are, roughly, for sorting stations by distance. */
data class Spot(val latitude: Double, val longitude: Double)

/** What the gas price card and page show. */
data class GasPricesState(
    val board: PriceBoard? = null,
    /** When this phone last downloaded the prices (epoch millis). */
    val fetchedAt: Long? = null,
    val here: Spot? = null,
    val loading: Boolean = false,
    /** The last download failed; older prices may still be showing. */
    val failed: Boolean = false,
)

/**
 * Downloads the Régie's price file each time the app comes to the front, keeps the last copy on
 * the phone so prices show right away (and offline), and finds where you are from the phone's
 * last known location (no GPS fix is started for this).
 */
class GasPriceRepository private constructor(private val context: Context) {
    private val _state = MutableStateFlow(GasPricesState())
    val state: StateFlow<GasPricesState> = _state.asStateFlow()
    private val lock = Mutex()
    private var loadedCache = false

    private val cacheFile get() = File(context.filesDir, CACHE_FILE)
    private val prefs get() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * Fresh prices from the Régie. Skipped when the last download is under a minute old (the Régie
     * itself only rebuilds the file about once a minute), unless [force].
     */
    suspend fun refresh(force: Boolean = false) {
        lock.withLock {
            if (!loadedCache) loadCache()
            updateLocation()
            val last = _state.value.fetchedAt
            if (!force && last != null && System.currentTimeMillis() - last < MIN_GAP_MS && !_state.value.failed) return
            _state.update { it.copy(loading = true) }
            val text = download()
            if (text == null) {
                _state.update { it.copy(loading = false, failed = true) }
                return
            }
            val board = withContext(Dispatchers.Default) {
                try {
                    GasPrices.parse(text)
                } catch (e: JSONException) {
                    Log.w(TAG, "Price file didn't parse", e)
                    null
                }
            }
            if (board == null || board.stations.isEmpty()) {
                _state.update { it.copy(loading = false, failed = true) }
                return
            }
            val now = System.currentTimeMillis()
            withContext(Dispatchers.IO) {
                try {
                    cacheFile.writeText(text)
                    prefs.edit().putLong(KEY_FETCHED_AT, now).apply()
                } catch (e: IOException) {
                    Log.w(TAG, "Couldn't keep the price file", e)
                }
            }
            _state.update { it.copy(board = board, fetchedAt = now, loading = false, failed = false) }
        }
    }

    private suspend fun loadCache() {
        loadedCache = true
        val board = withContext(Dispatchers.IO) {
            try {
                cacheFile.takeIf { it.exists() }?.readText()?.let(GasPrices::parse)
            } catch (e: IOException) {
                null
            } catch (e: JSONException) {
                null
            }
        } ?: return
        _state.update { it.copy(board = board, fetchedAt = prefs.getLong(KEY_FETCHED_AT, 0L).takeIf { t -> t > 0 }) }
    }

    @SuppressLint("MissingPermission")
    private suspend fun updateLocation() {
        if (!Permissions.hasLocation(context)) return
        val client = LocationServices.getFusedLocationProviderClient(context)
        val location = try {
            client.lastLocation.await()
                ?: withTimeoutOrNull(8_000) {
                    client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null).await()
                }
        } catch (e: Exception) {
            Log.w(TAG, "No location for nearby stations", e)
            null
        } ?: return
        _state.update { it.copy(here = Spot(location.latitude, location.longitude)) }
    }

    private suspend fun download(): String? = withContext(Dispatchers.IO) {
        val connection = URL(GasPrices.FEED_URL).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", Http.USER_AGENT)
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "Régie answered ${connection.responseCode}")
                return@withContext null
            }
            GasPrices.readMaybeGzipped(connection.inputStream).toString(Charsets.UTF_8).removePrefix("\uFEFF")
        } catch (e: IOException) {
            Log.w(TAG, "Price download failed", e)
            null
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val TAG = "GasPrices"
        private const val CACHE_FILE = "gas_prices.geojson"
        private const val PREFS = "gas_prices"
        private const val KEY_FETCHED_AT = "fetched_at"
        private const val MIN_GAP_MS = 60_000L

        @Volatile
        private var instance: GasPriceRepository? = null

        fun get(context: Context): GasPriceRepository =
            instance ?: synchronized(this) {
                instance ?: GasPriceRepository(context.applicationContext).also { instance = it }
            }
    }
}
