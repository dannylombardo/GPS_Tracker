package com.dannylombardo.gpstracker.trips

import com.dannylombardo.gpstracker.ui.LatLon

/**
 * Google's encoded polyline format (5 decimal places), which OSRM sends routes in.
 * A planned route is kept on the drive in this form, so it takes a few hundred bytes.
 */
object Polyline {

    fun decode(encoded: String): List<LatLon> {
        val points = ArrayList<LatLon>()
        var index = 0
        var lat = 0
        var lon = 0
        while (index < encoded.length) {
            val dLat = nextValue(encoded, index).also { index = it.second }.first ?: break
            val dLon = nextValue(encoded, index).also { index = it.second }.first ?: break
            lat += dLat
            lon += dLon
            points += LatLon(lat / 1e5, lon / 1e5)
        }
        return points
    }

    fun encode(points: List<LatLon>): String = buildString {
        var lastLat = 0
        var lastLon = 0
        for (point in points) {
            val lat = Math.round(point.latitude * 1e5).toInt()
            val lon = Math.round(point.longitude * 1e5).toInt()
            appendValue(lat - lastLat)
            appendValue(lon - lastLon)
            lastLat = lat
            lastLon = lon
        }
    }

    /** One signed number starting at [start], and where the next one starts; null if the text ran out. */
    private fun nextValue(encoded: String, start: Int): Pair<Int?, Int> {
        var index = start
        var result = 0
        var shift = 0
        while (true) {
            if (index >= encoded.length) return null to index
            val b = encoded[index++].code - 63
            result = result or ((b and 0x1f) shl shift)
            shift += 5
            if (b < 0x20) break
        }
        val value = if (result and 1 != 0) (result shr 1).inv() else result shr 1
        return value to index
    }

    private fun StringBuilder.appendValue(value: Int) {
        var v = if (value < 0) (value shl 1).inv() else value shl 1
        while (v >= 0x20) {
            append(((0x20 or (v and 0x1f)) + 63).toChar())
            v = v shr 5
        }
        append((v + 63).toChar())
    }
}
