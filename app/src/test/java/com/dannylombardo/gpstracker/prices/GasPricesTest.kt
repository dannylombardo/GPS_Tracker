package com.dannylombardo.gpstracker.prices

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.zip.GZIPOutputStream

class GasPricesTest {
    /** Shaped like the Régie's stations.geojson. */
    private val feed = """
        {"type":"FeatureCollection",
         "metadata":{"generated_at":"2026-12-27T16:30:00Z","total_stations":4},
         "features":[
          {"type":"Feature","geometry":{"type":"Point","coordinates":[-73.5700,45.5000]},
           "properties":{"Name":"Station Centre","brand":"Shell","Address":"100 rue Sainte-Catherine, Montréal","PostalCode":"H2X 1A1","Region":"Montréal",
             "Prices":[{"GasType":"Régulier","Price":"164.9¢","IsAvailable":true},
                       {"GasType":"Super","Price":"184,9 ¢","IsAvailable":true},
                       {"GasType":"Diesel","Price":"175.9¢","IsAvailable":false}]}},
          {"type":"Feature","geometry":{"type":"Point","coordinates":[-73.5800,45.5050]},
           "properties":{"Name":"","brand":"Costco","Address":"200 boul. Saint-Laurent, Montréal","Region":"Montréal",
             "Prices":[{"GasType":"Régulier","Price":"159.9¢","IsAvailable":true},
                       {"GasType":"Super","Price":null,"IsAvailable":false}]}},
          {"type":"Feature","geometry":{"type":"Point","coordinates":[0,0]},
           "properties":{"Name":"Nowhere","Address":"?","Prices":[]}},
          {"type":"Feature","geometry":{"type":"Point","coordinates":[-71.2000,46.8100]},
           "properties":{"Name":"Québec Nord","brand":"Aucun","Address":"1 rue du Pont, Québec","Region":"Capitale-Nationale",
             "Prices":[{"GasType":"Régulier","Price":"155.9¢","IsAvailable":true},
                       {"GasType":"Super","Price":"179.9¢","IsAvailable":true}]}}
         ]}
    """.trimIndent()

    @Test
    fun readsStationsAndPrices() {
        val board = GasPrices.parse(feed)
        assertEquals(Instant.parse("2026-12-27T16:30:00Z"), board.generatedAt)
        assertEquals(3, board.stations.size) // the 0,0 one has no real position

        val shell = board.stations[0]
        assertEquals("Station Centre", shell.title)
        assertEquals("Shell", shell.brand)
        assertEquals(164.9, shell.regular!!, 0.001)
        assertEquals(184.9, shell.premium!!, 0.001)
        assertNull(shell.diesel) // marked unavailable
        assertEquals(45.5, shell.latitude, 1e-9)
        assertEquals(-73.57, shell.longitude, 1e-9)

        val costco = board.stations[1]
        assertEquals("Costco", costco.title) // blank name falls back to the brand
        assertNull(costco.premium)

        assertNull(board.stations[2].brand) // "Aucun" means no brand
    }

    @Test
    fun pricesInAnyShape() {
        assertEquals(164.9, GasPrices.parseCents("164.9¢")!!, 0.001)
        assertEquals(164.9, GasPrices.parseCents("164,9 ¢")!!, 0.001)
        assertEquals(164.9, GasPrices.parseCents(164.9)!!, 0.001)
        assertEquals(164.9, GasPrices.parseCents("1.649")!!, 0.001)
        assertNull(GasPrices.parseCents(""))
        assertNull(GasPrices.parseCents("0¢"))
        assertNull(GasPrices.parseCents(null))
    }

    @Test
    fun fuelNames() {
        assertEquals("regular", GasPrices.fuelKind("Régulier"))
        assertEquals("regular", GasPrices.fuelKind("Regular"))
        assertEquals("premium", GasPrices.fuelKind("Super"))
        assertEquals("premium", GasPrices.fuelKind("Premium"))
        assertEquals("diesel", GasPrices.fuelKind("Diésel"))
        assertNull(GasPrices.fuelKind("E85"))
    }

    @Test
    fun nearbyIsNearestFirstAndCheapestPicksLowestPrice() {
        val board = GasPrices.parse(feed)
        val near = GasPrices.nearby(board.stations, 45.5001, -73.5701)
        assertEquals(listOf("Station Centre", "Costco"), near.map { it.station.title }) // Québec city is far
        assertEquals("Costco", GasPrices.cheapest(near, Fuel.Regular)!!.station.title)
        assertEquals("Station Centre", GasPrices.cheapest(near, Fuel.Premium)!!.station.title) // Costco has none
    }

    @Test
    fun searchIgnoresAccentsAndCase() {
        val board = GasPrices.parse(feed)
        val quebec = board.stations[2]
        assertTrue(GasPrices.matches(quebec, "quebec pont"))
        assertTrue(GasPrices.matches(board.stations[0], "h2x1a1"))
        assertTrue(GasPrices.matches(board.stations[0], "sainte catherine"))
        assertFalse(GasPrices.matches(quebec, "montreal"))
    }

    @Test
    fun unzipsOnlyWhenZipped() {
        val text = "{\"features\":[]}".toByteArray()
        val zipped = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text) } }.toByteArray()
        assertArrayEquals(text, GasPrices.readMaybeGzipped(ByteArrayInputStream(zipped)))
        assertArrayEquals(text, GasPrices.readMaybeGzipped(ByteArrayInputStream(text)))
    }

    @Test
    fun tiersSplitCheapestAndDearestQuarters() {
        val t = GasPrices.tiers(listOf(150.0, 155.0, 160.0, 165.0, 170.0))!!
        assertEquals(PriceTier.Cheap, t.tierOf(150.0))
        assertEquals(PriceTier.Middle, t.tierOf(160.0))
        assertEquals(PriceTier.Dear, t.tierOf(170.0))
        assertNull(GasPrices.tiers(emptyList()))
    }

    @Test
    fun cheapestInViewOnlyLooksInsideTheBox() {
        val board = GasPrices.parse(feed)
        // A box around Montreal: Costco is cheapest there, Quebec City is cheaper but outside.
        val mtl = GasPrices.cheapestIn(board.stations, Fuel.Regular, 45.4, -73.7, 45.6, -73.5)
        assertEquals("Costco", mtl!!.title)
        assertEquals("Station Centre", GasPrices.cheapestIn(board.stations, Fuel.Premium, 45.4, -73.7, 45.6, -73.5)!!.title)
        assertNull(GasPrices.cheapestIn(board.stations, Fuel.Regular, 50.0, -70.0, 51.0, -69.0))
    }
}
