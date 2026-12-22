package com.dannylombardo.gpstracker.garage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaceAddressesTest {
    private fun answer(props: String) =
        """{"type":"FeatureCollection","features":[{"type":"Feature","geometry":{"type":"Point","coordinates":[-75.7,45.4]},"properties":$props}]}"""

    @Test
    fun businessKeepsItsNameWithStreetAndTownUnder() {
        val a = PlaceAddresses.parse(
            answer("""{"osm_key":"shop","name":"Costco","housenumber":"1000","street":"Palladium Drive","city":"Ottawa","state":"Ontario"}"""),
            45.4, -75.7,
        )!!
        assertEquals("Costco", a.title)
        assertEquals("1000 Palladium Drive, Ottawa", a.detail)
        assertEquals("1000 Palladium Drive", a.street)
    }

    @Test
    fun houseShowsItsStreetAddress() {
        val a = PlaceAddresses.parse(
            answer("""{"osm_key":"building","housenumber":"12","street":"Elm Street","city":"Kanata","state":"Ontario"}"""),
            45.4, -75.7,
        )!!
        assertEquals("12 Elm Street", a.title)
        assertEquals("Kanata", a.detail)
    }

    @Test
    fun roadNameIsNotTreatedAsABusiness() {
        val a = PlaceAddresses.parse(
            answer("""{"osm_key":"highway","name":"Bank Street","street":"Bank Street","city":"Ottawa"}"""),
            45.4, -75.7,
        )!!
        assertEquals("Bank Street", a.title)
        assertEquals("Ottawa", a.detail)
    }

    @Test
    fun onlyATownGivesNearTown() {
        val a = PlaceAddresses.parse(answer("""{"osm_key":"place","village":"Carp","state":"Ontario"}"""), 45.4, -75.7)!!
        assertEquals("Near Carp", a.title)
        assertEquals("Ontario", a.detail)
    }

    @Test
    fun emptyAnswerGivesNothing() {
        assertNull(PlaceAddresses.parse("""{"type":"FeatureCollection","features":[]}""", 45.4, -75.7))
    }

    @Test
    fun keptAddressesSurviveSavingAndFitNearbySpots() {
        val list = listOf(
            PlaceAddress(45.4, -75.7, "Costco", "Palladium Drive, Ottawa", "Palladium Drive"),
            PlaceAddress(45.5, -75.6, "12 Elm Street", null, null),
        )
        val back = PlaceAddresses.decode(PlaceAddresses.encode(list))
        assertEquals(list, back)
        assertEquals("Costco", PlaceAddresses.nearest(back, 45.4005, -75.7)!!.title)
        assertNull(PlaceAddresses.nearest(back, 45.45, -75.65))
    }
}
