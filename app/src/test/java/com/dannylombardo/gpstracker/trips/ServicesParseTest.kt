package com.dannylombardo.gpstracker.trips

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServicesParseTest {

    @Test
    fun parsesPhotonPlaces() {
        val json = """
            {"type":"FeatureCollection","features":[
              {"type":"Feature","geometry":{"type":"Point","coordinates":[-75.6903,45.4236]},
               "properties":{"name":"Parliament Hill","street":"Wellington Street","city":"Ottawa","state":"Ontario","country":"Canada"}},
              {"type":"Feature","geometry":{"type":"Point","coordinates":[-75.70,45.41]},
               "properties":{"housenumber":"123","street":"Bank Street","city":"Ottawa","state":"Ontario"}},
              {"type":"Feature","geometry":{"type":"Point","coordinates":[-75.69,45.42]},
               "properties":{"name":"Ottawa","state":"Ontario","country":"Canada"}},
              {"type":"Feature","geometry":{"type":"Point","coordinates":[1.0]},"properties":{"name":"Broken"}}
            ]}
        """.trimIndent()
        val places = PlaceSearch.parse(json)
        assertEquals(3, places.size)
        assertEquals(Place("Parliament Hill", "Wellington Street, Ottawa, Ontario", 45.4236, -75.6903), places[0])
        assertEquals("123 Bank Street", places[1].name)
        assertEquals("Ottawa, Ontario", places[1].detail)
        assertEquals("Ottawa", places[2].name)
        assertEquals("Ontario", places[2].detail)
    }

    @Test
    fun photonUrlBiasesNearby() {
        val url = PlaceSearch.url("tim hortons", Place("", null, 45.4216, -75.6972), 8)
        assertTrue(url.contains("q=tim+hortons"))
        assertTrue(url.contains("&lat=45.422&lon=-75.697"))
        assertTrue(PlaceSearch.url("a b", null, 5).endsWith("limit=5"))
    }

    @Test
    fun parsesOsrmRoute() {
        val json = """{"code":"Ok","routes":[{"geometry":"_p~iF~ps|U_ulLnnqC","distance":12345.6,"duration":900.5,"weight":1}],"waypoints":[]}"""
        val route = Routing.parse(json)!!
        assertEquals(12345.6, route.distanceMeters, 1e-9)
        assertEquals(900_500L, route.durationMillis)
        assertEquals("_p~iF~ps|U_ulLnnqC", route.geometry)
    }

    @Test
    fun noRouteIsNull() {
        assertNull(Routing.parse("""{"code":"NoRoute","message":"Impossible route between points"}"""))
        assertNull(Routing.parse("""{"code":"Ok","routes":[]}"""))
    }

    @Test
    fun osrmUrlIsLonLat() {
        val url = Routing.url(Place("A", null, 45.0, -75.0), Place("B", null, 46.5, -74.25))
        assertTrue(url.contains("/driving/-75.000000,45.000000;-74.250000,46.500000?"))
    }
}

