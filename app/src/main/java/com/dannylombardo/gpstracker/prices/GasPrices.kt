package com.dannylombardo.gpstracker.prices

import com.dannylombardo.gpstracker.garage.DriveAnalysis
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.text.Normalizer
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.Locale
import java.util.zip.GZIPInputStream

/** The fuels the app shows. Diesel is read too, but not shown for now. */
enum class Fuel { Regular, Premium }

/** One gas station's pump prices, in cents per litre (null when it doesn't sell that fuel right now). */
data class StationPrice(
    val id: String,
    val name: String,
    val brand: String?,
    val address: String,
    val region: String?,
    val postalCode: String?,
    val latitude: Double,
    val longitude: Double,
    val regular: Double?,
    val premium: Double?,
    val diesel: Double?,
) {
    fun price(fuel: Fuel): Double? = when (fuel) {
        Fuel.Regular -> regular
        Fuel.Premium -> premium
    }

    /** "Costco" or "Shell", whichever says more. */
    val title: String get() = name.ifBlank { brand ?: address }
}

/** Every station's prices from one download of the Régie de l'énergie feed. */
data class PriceBoard(
    val stations: List<StationPrice>,
    /** When the Régie built the file, if it says. */
    val generatedAt: Instant?,
)

/** How a price compares with the stations around: cheapest quarter, middle half, dearest quarter. */
enum class PriceTier { Cheap, Middle, Dear }

/** The prices that split the cheapest quarter and the dearest quarter off. */
data class PriceTiers(val cheapUpTo: Double, val dearFrom: Double) {
    fun tierOf(cents: Double): PriceTier = when {
        cents <= cheapUpTo -> PriceTier.Cheap
        cents >= dearFrom && dearFrom > cheapUpTo -> PriceTier.Dear
        else -> PriceTier.Middle
    }
}

/** A station with how far it is from you, when we know where you are. */
data class NearStation(val station: StationPrice, val distanceM: Double?)

/**
 * Live pump prices from the Régie de l'énergie du Québec. Since 2026, Quebec law makes every
 * station report its prices to the Régie within minutes of a change; the Régie publishes them all
 * as one GeoJSON file (the one regieessencequebec.ca draws its map from). We download the whole
 * province and work out what's near on the phone, so your location never leaves it.
 */
object GasPrices {
    const val FEED_URL = "https://regieessencequebec.ca/stations.geojson.gz"

    /** "Near you" means within this distance. */
    const val NEARBY_M = 10_000.0

    /** The Régie's GeoJSON as stations. Stations with no position are dropped. */
    fun parse(json: String): PriceBoard {
        val root = JSONObject(json)
        val features = root.optJSONArray("features")
        val stations = ArrayList<StationPrice>(features?.length() ?: 0)
        if (features != null) {
            for (i in 0 until features.length()) {
                val feature = features.optJSONObject(i) ?: continue
                parseStation(feature)?.let(stations::add)
            }
        }
        val generatedAt = root.optJSONObject("metadata")?.optString("generated_at", "")
            ?.takeIf { it.isNotBlank() }
            ?.let { text ->
                try {
                    Instant.parse(text)
                } catch (e: DateTimeParseException) {
                    try {
                        java.time.OffsetDateTime.parse(text).toInstant()
                    } catch (e2: DateTimeParseException) {
                        null
                    }
                }
            }
        return PriceBoard(stations, generatedAt)
    }

    private fun parseStation(feature: JSONObject): StationPrice? {
        val coords = feature.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return null
        if (coords.length() < 2) return null
        val lon = coords.optDouble(0, Double.NaN)
        val lat = coords.optDouble(1, Double.NaN)
        if (lat.isNaN() || lon.isNaN() || (lat == 0.0 && lon == 0.0)) return null
        val p = feature.optJSONObject("properties") ?: return null
        fun text(vararg keys: String): String? = keys.firstNotNullOfOrNull { key ->
            p.optString(key, "").trim().takeIf { it.isNotEmpty() && it != "null" }
        }

        var regular: Double? = null
        var premium: Double? = null
        var diesel: Double? = null
        val prices = p.optJSONArray("Prices")
        if (prices != null) {
            for (i in 0 until prices.length()) {
                val item = prices.optJSONObject(i) ?: continue
                if (item.has("IsAvailable") && !item.optBoolean("IsAvailable", true)) continue
                val cents = parseCents(item.opt("Price")) ?: continue
                when (fuelKind(item.optString("GasType", ""))) {
                    "regular" -> regular = cents
                    "premium" -> premium = cents
                    "diesel" -> diesel = cents
                }
            }
        }

        val address = text("Address", "address") ?: ""
        val brand = text("brand", "Brand", "Banner")?.takeUnless { it.equals("aucun", ignoreCase = true) }
        val name = text("Name", "name") ?: brand ?: address
        val id = text("id", "Id", "ID") ?: feature.opt("id")?.toString()?.takeIf { it.isNotBlank() && it != "null" }
            ?: String.format(Locale.US, "%s@%.5f,%.5f", address, lat, lon)
        return StationPrice(
            id = id,
            name = name,
            brand = brand,
            address = address,
            region = text("Region", "region"),
            postalCode = text("PostalCode", "postal_code"),
            latitude = lat,
            longitude = lon,
            regular = regular,
            premium = premium,
            diesel = diesel,
        )
    }

    /** "Régulier", "Super", "Diesel" (and any English spelling) as one of our fuel names. */
    internal fun fuelKind(gasType: String): String? {
        val plain = Normalizer.normalize(gasType, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
            .lowercase(Locale.ROOT)
            .trim()
        return when {
            plain.startsWith("reg") || plain.startsWith("ordinaire") -> "regular"
            plain.startsWith("super") || plain.startsWith("prem") -> "premium"
            plain.startsWith("diesel") -> "diesel"
            else -> null
        }
    }

    /** "164.9¢", "164,9 ¢" or 164.9 as cents per litre. A dollar figure like 1.649 is turned into cents. */
    internal fun parseCents(raw: Any?): Double? {
        val value = when (raw) {
            null, JSONObject.NULL -> return null
            is Number -> raw.toDouble()
            else -> raw.toString().replace("¢", "").replace("$", "").replace(',', '.').trim().toDoubleOrNull()
        } ?: return null
        val cents = if (value < 10) value * 100 else value
        return cents.takeIf { it in 30.0..500.0 }
    }

    /** Stations near a spot, nearest first. */
    fun nearby(stations: List<StationPrice>, latitude: Double, longitude: Double, radiusM: Double = NEARBY_M): List<NearStation> =
        withDistance(stations, latitude, longitude)
            .filter { (it.distanceM ?: Double.MAX_VALUE) <= radiusM }
            .sortedBy { it.distanceM }

    fun withDistance(stations: List<StationPrice>, latitude: Double?, longitude: Double?): List<NearStation> =
        stations.map { s ->
            NearStation(
                s,
                if (latitude != null && longitude != null) {
                    DriveAnalysis.metersBetween(latitude, longitude, s.latitude, s.longitude)
                } else {
                    null
                },
            )
        }

    /** The cheapest station for a fuel; nearer wins a tie. */
    fun cheapest(stations: List<NearStation>, fuel: Fuel): NearStation? =
        stations.filter { it.station.price(fuel) != null }
            .minWithOrNull(compareBy<NearStation> { it.station.price(fuel) }.thenBy { it.distanceM ?: Double.MAX_VALUE })

    /** The cheapest station for a fuel inside a box on the map (what's on screen). */
    fun cheapestIn(
        stations: List<StationPrice>,
        fuel: Fuel,
        south: Double,
        west: Double,
        north: Double,
        east: Double,
    ): StationPrice? =
        stations.filter { it.latitude in south..north && it.longitude in west..east && it.price(fuel) != null }
            .minByOrNull { it.price(fuel)!! }

    /** The quarter marks of a set of prices, or null with none. */
    fun tiers(prices: List<Double>): PriceTiers? {
        if (prices.isEmpty()) return null
        val sorted = prices.sorted()
        fun at(q: Double) = sorted[((sorted.size - 1) * q).toInt()]
        return PriceTiers(at(0.25), at(0.75))
    }

    /** Matches a search against the station's name, brand, address, region and postal code. */
    fun matches(station: StationPrice, query: String): Boolean {
        val words = plain(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return true
        val haystack = plain(
            listOfNotNull(station.name, station.brand, station.address, station.region, station.postalCode).joinToString(" "),
        )
        val compact = haystack.replace(" ", "")
        return words.all { it in haystack || it in compact }
    }

    private fun plain(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    /** Guards against a broken answer filling the phone. */
    private const val MAX_BYTES = 40 * 1024 * 1024

    /**
     * The file is a .gz; depending on the server's headers the phone may already have
     * unzipped it, so look at the first two bytes before unzipping.
     */
    fun readMaybeGzipped(input: InputStream): ByteArray {
        val buffered = BufferedInputStream(input)
        buffered.mark(2)
        val b1 = buffered.read()
        val b2 = buffered.read()
        buffered.reset()
        val source: InputStream = if (b1 == 0x1f && b2 == 0x8b) GZIPInputStream(buffered) else buffered
        val out = ByteArrayOutputStream()
        val chunk = ByteArray(64 * 1024)
        source.use {
            while (true) {
                val n = it.read(chunk)
                if (n < 0) break
                out.write(chunk, 0, n)
                if (out.size() > MAX_BYTES) throw IOException("Price file too big")
            }
        }
        return out.toByteArray()
    }
}
