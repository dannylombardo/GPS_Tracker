package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.Trip
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * All-time fun facts for the Stats tab, worked out from your own drives (the ones that
 * count towards your totals) and every fill-up that isn't in Recently deleted.
 */
object FunStats {
    /** Once around the equator. */
    const val EARTH_KM = 40_075.0

    /** Average distance to the Moon. */
    const val MOON_KM = 384_400.0

    /** kg of CO2 from burning one litre of petrol. */
    const val CO2_KG_PER_LITRE = 2.31

    data class Summary(
        val totalKm: Double,
        val driveCount: Int,
        val totalMillis: Long,
        val daysDriven: Int,
        val averageDriveKm: Double?,
        /** Distance over time behind the wheel, for drives with a real start and end time. */
        val averageSpeedKmh: Double?,
        val earthLaps: Double,
        val moonShare: Double,
        val favouriteWeekday: DayOfWeek?,
        val favouriteHour: Int?,
        val busiestMonth: YearMonth?,
        val busiestMonthKm: Double,
        /** Share of the distance driven on Saturdays and Sundays. */
        val weekendShare: Double?,
        /** Drives starting between 22:00 and 04:59. */
        val nightDrives: Int,
        /** Drives starting between 05:00 and 06:59. */
        val earlyDrives: Int,
        val firstDrive: LocalDate?,
        val litres: Double,
        val fuelMoney: Double,
        val fillUps: Int,
        val co2Kg: Double,
    )

    fun of(trips: List<Trip>, fuelUps: List<FuelUp>, zone: ZoneId): Summary {
        val mine = trips.filter { it.endTime != null && it.countsAsMine && it.deletedAt == null }
        val totalMeters = mine.sumOf { it.distanceMeters }
        val timed = mine.filter { (it.endTime ?: 0) > it.startTime }
        val totalMillis = timed.sumOf { it.endTime!! - it.startTime }
        val timedMeters = timed.sumOf { it.distanceMeters }
        val starts = mine.map { it to Instant.ofEpochMilli(it.startTime).atZone(zone) }

        // Favourites go by distance, so a weekly road trip beats a dozen trips to the shop.
        val byWeekday = starts.groupBy({ it.second.dayOfWeek }, { it.first.distanceMeters })
        val byHour = starts.groupBy({ it.second.hour }, { it.first.distanceMeters })
        val byMonth = starts.groupBy({ YearMonth.from(it.second) }, { it.first.distanceMeters })
        val busiest = byMonth.maxByOrNull { it.value.sum() }
        val weekendMeters = starts
            .filter { it.second.dayOfWeek == DayOfWeek.SATURDAY || it.second.dayOfWeek == DayOfWeek.SUNDAY }
            .sumOf { it.first.distanceMeters }

        val fills = fuelUps.filter { it.deletedAt == null }
        val litres = fills.sumOf { it.litres }
        val totalKm = totalMeters / 1000
        return Summary(
            totalKm = totalKm,
            driveCount = mine.size,
            totalMillis = totalMillis,
            daysDriven = starts.map { it.second.toLocalDate() }.distinct().size,
            averageDriveKm = if (mine.isEmpty()) null else totalKm / mine.size,
            averageSpeedKmh = if (totalMillis > 0) timedMeters / 1000 / (totalMillis / 3_600_000.0) else null,
            earthLaps = totalKm / EARTH_KM,
            moonShare = totalKm / MOON_KM,
            favouriteWeekday = byWeekday.maxByOrNull { it.value.sum() }?.key,
            favouriteHour = byHour.maxByOrNull { it.value.sum() }?.key,
            busiestMonth = busiest?.key,
            busiestMonthKm = (busiest?.value?.sum() ?: 0.0) / 1000,
            weekendShare = if (totalMeters > 0) weekendMeters / totalMeters else null,
            nightDrives = starts.count { it.second.hour >= 22 || it.second.hour < 5 },
            earlyDrives = starts.count { it.second.hour in 5..6 },
            firstDrive = starts.minOfOrNull { it.second.toLocalDate() },
            litres = litres,
            fuelMoney = fills.sumOf { it.totalCost },
            fillUps = fills.size,
            co2Kg = litres * CO2_KG_PER_LITRE,
        )
    }
}

/** How far one car goes: this week, month and year, and its usual month. */
object Mileage {
    data class Summary(
        val weekKm: Double,
        val monthKm: Double,
        val yearKm: Double,
        /** Average per month since the car's first drive, counting the month it started as a whole one. */
        val kmPerMonth: Double?,
    )

    /** [trips] should already be just this car's drives that count for it. */
    fun of(trips: List<Trip>, zone: ZoneId, today: LocalDate): Summary {
        val done = trips.filter { it.endTime != null && it.deletedAt == null }
        val dated = done.map { Instant.ofEpochMilli(it.startTime).atZone(zone).toLocalDate() to it.distanceMeters }
        val weekStart = today.minusDays((today.dayOfWeek.value - 1).toLong())
        val month = YearMonth.from(today)
        fun km(filter: (LocalDate) -> Boolean) = dated.filter { filter(it.first) && !it.first.isAfter(today) }.sumOf { it.second } / 1000
        val first = dated.minOfOrNull { it.first }
        val months = first?.let { ChronoUnit.MONTHS.between(YearMonth.from(it), month) + 1 }
        return Summary(
            weekKm = km { !it.isBefore(weekStart) },
            monthKm = km { YearMonth.from(it) == month },
            yearKm = km { it.year == today.year },
            kmPerMonth = months?.let { dated.sumOf { d -> d.second } / 1000 / it },
        )
    }
}
