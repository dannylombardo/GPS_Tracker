package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.Trip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

class FunStatsTest {
    private val zone = ZoneOffset.UTC
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val monday = LocalDate.of(2026, 3, 2).atStartOfDay(zone).toInstant().toEpochMilli()

    private fun trip(id: Long, start: Long, km: Double, minutes: Long = 60, mine: Boolean? = null, notMyCar: Boolean = false, deleted: Boolean = false) =
        Trip(
            id = id,
            startTime = start,
            endTime = start + minutes * 60_000,
            distanceMeters = km * 1000,
            carId = 1,
            isMine = mine,
            notMyCar = notMyCar,
            deletedAt = if (deleted) start else null,
        )

    @Test
    fun countsOnlyYourOwnDrives() {
        val trips = listOf(
            trip(1, monday + 8 * hour, 30.0),
            trip(2, monday + 9 * hour, 50.0, mine = false),
            trip(3, monday + 10 * hour, 70.0, notMyCar = true),
            trip(4, monday + 11 * hour, 90.0, deleted = true),
            trip(5, monday + day + 17 * hour, 10.0, minutes = 30, mine = true),
        )
        val s = FunStats.of(trips, emptyList(), zone)
        assertEquals(40.0, s.totalKm, 1e-9)
        assertEquals(2, s.driveCount)
        assertEquals(2, s.daysDriven)
        assertEquals(20.0, s.averageDriveKm!!, 1e-9)
        // 40 km in 1.5 h.
        assertEquals(40 / 1.5, s.averageSpeedKmh!!, 1e-9)
        assertEquals(LocalDate.of(2026, 3, 2), s.firstDrive)
    }

    @Test
    fun favouritesGoByDistanceNotCount() {
        val trips = listOf(
            trip(1, monday + 8 * hour, 2.0),
            trip(2, monday + day + 8 * hour, 2.0),
            trip(3, monday + 2 * day + 8 * hour, 2.0),
            trip(4, monday + 5 * day + 14 * hour, 300.0), // Saturday road trip
        )
        val s = FunStats.of(trips, emptyList(), zone)
        assertEquals(DayOfWeek.SATURDAY, s.favouriteWeekday)
        assertEquals(14, s.favouriteHour)
        assertEquals(YearMonth.of(2026, 3), s.busiestMonth)
        assertEquals(300.0 / 306.0, s.weekendShare!!, 1e-9)
    }

    @Test
    fun nightAndEarlyDrives() {
        val trips = listOf(
            trip(1, monday + 23 * hour, 5.0),
            trip(2, monday + day + 2 * hour, 5.0),
            trip(3, monday + day + 5 * hour, 5.0),
            trip(4, monday + day + 7 * hour, 5.0),
        )
        val s = FunStats.of(trips, emptyList(), zone)
        assertEquals(2, s.nightDrives)
        assertEquals(1, s.earlyDrives)
    }

    @Test
    fun fuelTotalsSkipTheBin() {
        val fuel = listOf(
            FuelUp(id = 1, time = monday, litres = 40.0, pricePerLitre = 1.5),
            FuelUp(id = 2, time = monday, litres = 10.0, pricePerLitre = 2.0, deletedAt = monday),
        )
        val s = FunStats.of(emptyList(), fuel, zone)
        assertEquals(40.0, s.litres, 1e-9)
        assertEquals(60.0, s.fuelMoney, 1e-9)
        assertEquals(1, s.fillUps)
        assertEquals(40 * FunStats.CO2_KG_PER_LITRE, s.co2Kg, 1e-9)
        assertNull(s.averageSpeedKmh)
        assertNull(s.favouriteWeekday)
    }

    @Test
    fun earthAndMoon() {
        val s = FunStats.of(listOf(trip(1, monday, FunStats.EARTH_KM / 2)), emptyList(), zone)
        assertEquals(0.5, s.earthLaps, 1e-9)
        assertEquals(FunStats.EARTH_KM / 2 / FunStats.MOON_KM, s.moonShare, 1e-9)
    }

    @Test
    fun mileageSplitsWeekMonthAndYear() {
        val today = LocalDate.of(2026, 3, 4) // Wednesday
        fun at(date: LocalDate) = date.atStartOfDay(zone).toInstant().toEpochMilli() + 9 * hour
        val trips = listOf(
            trip(1, at(LocalDate.of(2026, 1, 10)), 100.0),
            trip(2, at(LocalDate.of(2026, 2, 27)), 50.0),
            trip(3, at(LocalDate.of(2026, 3, 1)), 20.0), // Sunday before this week
            trip(4, at(LocalDate.of(2026, 3, 3)), 10.0),
            trip(5, at(LocalDate.of(2025, 12, 31)), 60.0),
        )
        val m = Mileage.of(trips, zone, today)
        assertEquals(10.0, m.weekKm, 1e-9)
        assertEquals(30.0, m.monthKm, 1e-9)
        assertEquals(180.0, m.yearKm, 1e-9)
        // Dec, Jan, Feb, Mar = 4 months for 240 km.
        assertEquals(60.0, m.kmPerMonth!!, 1e-9)
    }

    @Test
    fun mileageWithNoDrives() {
        val m = Mileage.of(emptyList(), zone, LocalDate.of(2026, 3, 4))
        assertEquals(0.0, m.yearKm, 1e-9)
        assertNull(m.kmPerMonth)
    }
}
