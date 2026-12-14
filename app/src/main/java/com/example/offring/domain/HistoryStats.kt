package com.example.offring.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * Total sin número para las estadísticas (D-46): rechazos de un cuarto de hora UTC. Todas las zonas
 * horarias difieren de UTC en múltiplos de 15 minutos, así que un cuarto de hora cae entero en una
 * misma hora local; el día y la hora se calculan al mostrar, con la zona vigente.
 */
data class RejectionSlot(val slot: Long, val calls: Int)

object StatsSlots {
    const val SLOT_MILLIS = 15 * 60_000L

    fun of(timestampMillis: Long): Long = Math.floorDiv(timestampMillis, SLOT_MILLIS)

    fun startMillis(slot: Long): Long = slot * SLOT_MILLIS
}

data class DayCount(val date: LocalDate, val calls: Int)

data class WeekdayCount(val day: DayOfWeek, val calls: Int)

/** Número con varios rechazos en el historial retenido; [number] es el formato más reciente. */
data class RepeatedNumber(val number: String, val calls: Int, val firstMillis: Long, val lastMillis: Long)

data class HistoryStats(
    val today: Int = 0,
    val week: Int = 0,
    val month: Int = 0,
    val year: Int = 0,
    val total: Int = 0,
    /** Primer día con un rechazo contado. */
    val since: LocalDate? = null,
    val weekStart: DayOfWeek = StatsCalculator.weekStart,
    /** Últimos [StatsCalculator.RECENT_DAYS] días, del más antiguo a hoy, incluidos los días sin rechazos. */
    val recentDays: List<DayCount> = emptyList(),
    /** Siete totales, empezando por [weekStart]. */
    val byWeekday: List<WeekdayCount> = emptyList(),
    /** Veinticuatro totales por hora local, de 0 a 23. */
    val byHour: List<Int> = List(24) { 0 },
    /** Día con más rechazos de todo lo contado; si empatan, el más reciente. */
    val recordDay: DayCount? = null,
    /** Dos o más rechazos en el historial retenido, del más al menos repetido. */
    val repeated: List<RepeatedNumber> = emptyList(),
    /** Números distintos en el historial retenido. */
    val distinctNumbers: Int = 0,
) {
    val isEmpty: Boolean get() = total == 0
    val recentTotal: Int get() = recentDays.sumOf { it.calls }
    val recentActiveDays: Int get() = recentDays.count { it.calls > 0 }
    val recentAverage: Double get() = if (recentDays.isEmpty()) 0.0 else recentTotal.toDouble() / recentDays.size
}

/** Cálculo puro de las estadísticas: solo usa datos guardados en el teléfono. */
object StatsCalculator {
    const val RECENT_DAYS = 30
    const val MAX_REPEATED = 5

    /** La app usa el formato de México: la semana empieza en domingo (CLDR es-MX). */
    val weekStart: DayOfWeek = WeekFields.of(Locale.forLanguageTag("es-MX")).firstDayOfWeek

    /** Índices con el valor máximo; vacío si todo es cero. */
    fun peaks(values: List<Int>): List<Int> {
        val max = values.maxOrNull() ?: 0
        if (max <= 0) return emptyList()
        return values.indices.filter { values[it] == max }
    }

    fun compute(
        slots: List<RejectionSlot>,
        records: List<Rejection>,
        today: LocalDate,
        zone: ZoneId,
        plan: CountryPlan = CountryPlan.MX,
        firstDay: DayOfWeek = weekStart,
    ): HistoryStats {
        val weekFrom = today.with(TemporalAdjusters.previousOrSame(firstDay))
        val monthFrom = today.withDayOfMonth(1)
        val yearFrom = today.withDayOfYear(1)
        val recentFrom = today.minusDays(RECENT_DAYS - 1L)

        val perDay = HashMap<LocalDate, Int>()
        val byHour = IntArray(24)
        val byWeekday = IntArray(7)
        var total = 0
        for (slot in slots) {
            if (slot.calls <= 0) continue
            val local = Instant.ofEpochMilli(StatsSlots.startMillis(slot.slot)).atZone(zone)
            val date = local.toLocalDate()
            perDay.merge(date, slot.calls, Int::plus)
            byHour[local.hour] += slot.calls
            byWeekday[date.dayOfWeek.ordinal] += slot.calls
            total += slot.calls
        }

        fun between(from: LocalDate) = perDay.entries.sumOf { (date, calls) -> if (date in from..today) calls else 0 }

        val recordDay = perDay.entries
            .maxWithOrNull(compareBy<Map.Entry<LocalDate, Int>> { it.value }.thenBy { it.key })
            ?.let { DayCount(it.key, it.value) }

        val groups = records.groupBy { PhoneNumbers.attemptKey(it.number, plan) ?: it.number.trim() }
        val repeated = groups.values
            .filter { it.size >= 2 }
            .map { calls ->
                val latest = calls.maxBy { it.timestampMillis }
                RepeatedNumber(latest.number, calls.size, calls.minOf { it.timestampMillis }, latest.timestampMillis)
            }
            .sortedWith(compareByDescending<RepeatedNumber> { it.calls }.thenByDescending { it.lastMillis })
            .take(MAX_REPEATED)

        return HistoryStats(
            today = perDay[today] ?: 0,
            week = between(weekFrom),
            month = between(monthFrom),
            year = between(yearFrom),
            total = total,
            since = perDay.keys.minOrNull(),
            weekStart = firstDay,
            recentDays = (0 until RECENT_DAYS).map { offset ->
                val date = recentFrom.plusDays(offset.toLong())
                DayCount(date, perDay[date] ?: 0)
            },
            byWeekday = (0 until 7).map { offset ->
                val day = firstDay.plus(offset.toLong())
                WeekdayCount(day, byWeekday[day.ordinal])
            },
            byHour = byHour.toList(),
            recordDay = recordDay,
            repeated = repeated,
            distinctNumbers = groups.size,
        )
    }
}
