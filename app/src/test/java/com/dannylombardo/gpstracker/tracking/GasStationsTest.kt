package com.dannylombardo.gpstracker.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GasStationsTest {

    private val metersPerDegreeLat = 111_195.0

    private fun stopAt(northMeters: Double, isDriveEnd: Boolean = false) =
        Stop(45.0 + northMeters / metersPerDegreeLat, -75.0, 0, isDriveEnd)

    private fun stationAt(northMeters: Double, name: String? = "Esso") =
        GasStation(name, 45.0 + northMeters / metersPerDegreeLat, -75.0)

    @Test
    fun urlAsksPhotonForFuelStationsAroundTheStop() {
        val url = GasStations.url(stopAt(0.0))
        assertTrue(url.startsWith("https://photon.komoot.io/reverse?"))
        assertTrue(url.contains("lat=45.000000&lon=-75.000000"))
        assertTrue(url.contains("osm_tag=amenity:fuel"))
        assertTrue(url.contains("radius=0.15"))
    }

    @Test
    fun parsesPhotonGeoJson() {
        val json = """
            {"type":"FeatureCollection","features":[
              {"type":"Feature","geometry":{"type":"Point","coordinates":[-79.38,43.651]},
               "properties":{"osm_key":"amenity","osm_value":"fuel","name":"Shell Queen St"}},
              {"type":"Feature","geometry":{"type":"Point","coordinates":[-79.381,43.652]},
               "properties":{"osm_key":"amenity","osm_value":"fuel"}},
              {"type":"Feature","geometry":{"type":"Point","coordinates":[-79.382,43.653]},
               "properties":{"osm_key":"shop","osm_value":"convenience","name":"Not a station"}},
              {"type":"Feature","geometry":{"type":"Point","coordinates":[]},"properties":{}}
            ]}
        """.trimIndent()
        val stations = GasStations.parse(json)
        assertEquals(2, stations.size)
        assertEquals("Shell Queen St", stations[0].name)
        assertNull(stations[1].name)
        assertEquals(43.651, stations[0].latitude, 1e-9)
        assertEquals(-79.38, stations[0].longitude, 1e-9)
    }

    @Test
    fun matchesOnlyStationsCloseToAStop() {
        assertNull(GasStations.match(listOf(stopAt(0.0, isDriveEnd = true)), listOf(stationAt(150.0))))
        val visit = GasStations.match(listOf(stopAt(0.0, isDriveEnd = true)), listOf(stationAt(40.0)))
        assertEquals("Esso", visit?.station?.name)
    }

    @Test
    fun driveEndWinsOverACloserMidDriveStop() {
        val midDrive = stopAt(0.0)
        val end = stopAt(5_000.0, isDriveEnd = true)
        val visit = GasStations.match(
            listOf(midDrive, end),
            listOf(stationAt(5.0, "Near mid"), stationAt(5_060.0, "At end")),
        )
        assertEquals("At end", visit?.station?.name)
        assertEquals(end, visit?.stop)
    }
}
