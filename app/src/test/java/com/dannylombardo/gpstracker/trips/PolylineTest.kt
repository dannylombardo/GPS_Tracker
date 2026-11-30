package com.dannylombardo.gpstracker.trips

import com.dannylombardo.gpstracker.ui.LatLon
import org.junit.Assert.assertEquals
import org.junit.Test

class PolylineTest {

    @Test
    fun decodesGooglesExample() {
        // The worked example from Google's polyline format documentation.
        val points = Polyline.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, points.size)
        assertEquals(38.5, points[0].latitude, 1e-9)
        assertEquals(-120.2, points[0].longitude, 1e-9)
        assertEquals(40.7, points[1].latitude, 1e-9)
        assertEquals(-120.95, points[1].longitude, 1e-9)
        assertEquals(43.252, points[2].latitude, 1e-9)
        assertEquals(-126.453, points[2].longitude, 1e-9)
    }

    @Test
    fun encodeRoundTrips() {
        val points = listOf(LatLon(45.42153, -75.69719), LatLon(45.5017, -73.56739), LatLon(-33.86882, 151.20929))
        val back = Polyline.decode(Polyline.encode(points))
        assertEquals(points.size, back.size)
        points.zip(back).forEach { (a, b) ->
            assertEquals(a.latitude, b.latitude, 1e-5)
            assertEquals(a.longitude, b.longitude, 1e-5)
        }
        assertEquals("_p~iF~ps|U_ulLnnqC_mqNvxq`@", Polyline.encode(Polyline.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@")))
    }

    @Test
    fun stopsAtTruncatedText() {
        assertEquals(1, Polyline.decode("_p~iF~ps|U_ulL").size)
        assertEquals(0, Polyline.decode("").size)
    }
}
