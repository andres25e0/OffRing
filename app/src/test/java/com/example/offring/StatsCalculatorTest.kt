package com.example.offring

import com.example.offring.domain.CountryPlan
import com.example.offring.domain.DayCount
import com.example.offring.domain.DecisionReason
import com.example.offring.domain.Rejection
import com.example.offring.domain.RejectionSlot
import com.example.offring.domain.StatsCalculator
import com.example.offring.domain.StatsSlots
import com.example.offring.fakes.MEXICO_CITY
import com.example.offring.fakes.millisAt
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** D-46: estadísticas calculadas solo con datos del teléfono. */
class StatsCalculatorTest {
    private val today = LocalDate.parse("2026-12-12") // sábado

    private fun slot(localTime: String, calls: Int = 1, zone: ZoneId = MEXICO_CITY) =
        RejectionSlot(StatsSlots.of(millisAt(localTime, zone)), calls)

    private fun rejection(id: Long, number: String, localTime: String) =
        Rejection(id, number, millisAt(localTime), DecisionReason.UNSAVED_NUMBER)

    private val slots = listOf(
        slot("2026-12-12T09:10:00", calls = 2), // hoy
        slot("2026-12-06T23:50:00"), // domingo: primer día de esta semana
        slot("2026-12-05T10:00:00", calls = 3), // sábado de la semana anterior, este mes
        slot("2026-11-30T08:00:00"), // lunes, mes anterior
        slot("2025-12-31T22:00:00", calls = 4), // miércoles del año anterior
    )

    @Test
    fun mexicanWeeksStartOnSunday() {
        assertEquals(DayOfWeek.SUNDAY, StatsCalculator.weekStart)
    }

    @Test
    fun totalsByPeriodUseLocalCalendarDays() {
        val stats = StatsCalculator.compute(slots, emptyList(), today, MEXICO_CITY)
        assertEquals(2, stats.today)
        assertEquals(3, stats.week)
        assertEquals(6, stats.month)
        assertEquals(7, stats.year)
        assertEquals(11, stats.total)
        assertEquals(LocalDate.parse("2025-12-31"), stats.since)
        assertEquals(DayCount(LocalDate.parse("2025-12-31"), 4), stats.recordDay)
    }

    @Test
    fun weekdaysStartOnSundayAndHoursAreLocal() {
        val stats = StatsCalculator.compute(slots, emptyList(), today, MEXICO_CITY)
        assertEquals(
            listOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY),
            stats.byWeekday.map { it.day },
        )
        assertEquals(listOf(1, 1, 0, 4, 0, 0, 5), stats.byWeekday.map { it.calls })
        val expectedHours = IntArray(24).also { it[8] = 1; it[9] = 2; it[10] = 3; it[22] = 4; it[23] = 1 }.toList()
        assertEquals(expectedHours, stats.byHour)
    }

    @Test
    fun recentDaysCoverThirtyCalendarDaysIncludingEmptyOnes() {
        val stats = StatsCalculator.compute(slots, emptyList(), today, MEXICO_CITY)
        assertEquals(30, stats.recentDays.size)
        assertEquals(LocalDate.parse("2026-11-13"), stats.recentDays.first().date)
        assertEquals(today, stats.recentDays.last().date)
        assertEquals(7, stats.recentTotal)
        assertEquals(4, stats.recentActiveDays)
        assertEquals(7 / 30.0, stats.recentAverage, 1e-9)
    }

    @Test
    fun theSameStoredTotalsFollowTheCurrentTimeZone() {
        // 03:30 UTC del sábado es viernes 21:30 en la Ciudad de México.
        val instant = Instant.parse("2026-12-12T03:30:00Z").toEpochMilli()
        val stored = listOf(RejectionSlot(StatsSlots.of(instant), 1))
        val mexico = StatsCalculator.compute(stored, emptyList(), today, MEXICO_CITY)
        assertEquals(1, mexico.byHour[21])
        assertEquals(DayOfWeek.FRIDAY, mexico.byWeekday.single { it.calls == 1 }.day)
        val utc = StatsCalculator.compute(stored, emptyList(), today, ZoneOffset.UTC)
        assertEquals(1, utc.byHour[3])
        assertEquals(1, utc.today)
    }

    @Test
    fun quarterHourTotalsLandInTheRightHourForHalfHourZones() {
        val india = ZoneId.of("Asia/Kolkata") // UTC+5:30
        // 03:20 UTC = 08:50 en India; su cuarto de hora empieza a las 03:15 UTC = 08:45: misma hora.
        val instant = Instant.parse("2026-12-12T03:20:00Z").toEpochMilli()
        val stats = StatsCalculator.compute(listOf(RejectionSlot(StatsSlots.of(instant), 1)), emptyList(), today, india)
        assertEquals(1, stats.byHour[8])
    }

    @Test
    fun repeatedNumbersGroupFormatsOfTheSameNumber() {
        val records = listOf(
            rejection(1, "5512345678", "2026-12-01T10:00:00"),
            rejection(2, "+52 55 1234 5678", "2026-12-10T11:00:00"),
            rejection(3, "+525598765432", "2026-12-02T09:00:00"),
            rejection(4, "+525598765432", "2026-12-03T09:00:00"),
            rejection(5, "+525598765432", "2026-12-04T09:00:00"),
            rejection(6, "+525511112222", "2026-12-05T09:00:00"),
        )
        val stats = StatsCalculator.compute(emptyList(), records, today, MEXICO_CITY, CountryPlan.MX)
        assertEquals(listOf(3, 2), stats.repeated.map { it.calls })
        assertEquals("+525598765432", stats.repeated[0].number)
        val second = stats.repeated[1]
        assertEquals("El formato más reciente es el que se muestra", "+52 55 1234 5678", second.number)
        assertEquals(millisAt("2026-12-01T10:00:00"), second.firstMillis)
        assertEquals(millisAt("2026-12-10T11:00:00"), second.lastMillis)
        assertEquals(3, stats.distinctNumbers)
    }

    @Test
    fun onlyTheFiveMostRepeatedNumbersAreListed() {
        val records = (0 until 7).flatMap { n ->
            val number = "+52551234560$n"
            listOf(rejection(n * 2L, number, "2026-12-0${n + 1}T08:00:00"), rejection(n * 2L + 1, number, "2026-12-0${n + 1}T09:00:00"))
        }
        val stats = StatsCalculator.compute(emptyList(), records, today, MEXICO_CITY)
        assertEquals(StatsCalculator.MAX_REPEATED, stats.repeated.size)
        // Empate en cantidad: primero el más reciente.
        assertEquals("+525512345606", stats.repeated.first().number)
    }

    @Test
    fun noDataMeansAnEmptyButCompleteResult() {
        val stats = StatsCalculator.compute(emptyList(), emptyList(), today, MEXICO_CITY)
        assertTrue(stats.isEmpty)
        assertNull(stats.since)
        assertNull(stats.recordDay)
        assertEquals(30, stats.recentDays.size)
        assertEquals(7, stats.byWeekday.size)
        assertEquals(24, stats.byHour.size)
        assertTrue(stats.repeated.isEmpty())
    }

    @Test
    fun peaksListEveryTiedMaximum() {
        assertEquals(listOf(1, 2), StatsCalculator.peaks(listOf(0, 3, 3, 1)))
        assertTrue(StatsCalculator.peaks(listOf(0, 0, 0)).isEmpty())
        assertTrue(StatsCalculator.peaks(emptyList()).isEmpty())
    }

    @Test
    fun recordDayTiesPreferTheMostRecentDay() {
        val tied = listOf(slot("2026-12-01T10:00:00", calls = 2), slot("2026-12-08T10:00:00", calls = 2))
        assertEquals(LocalDate.parse("2026-12-08"), StatsCalculator.compute(tied, emptyList(), today, MEXICO_CITY).recordDay?.date)
    }

    @Test
    fun slotsUseFloorDivisionOfFifteenMinutes() {
        assertEquals(0L, StatsSlots.of(StatsSlots.SLOT_MILLIS - 1))
        assertEquals(1L, StatsSlots.of(StatsSlots.SLOT_MILLIS))
        assertEquals(StatsSlots.SLOT_MILLIS * 7, StatsSlots.startMillis(7))
    }
}
