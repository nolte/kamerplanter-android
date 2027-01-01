package io.github.nolte.kamerplanter.feature.plants.calendar

import io.github.nolte.kamerplanter.core.network.CATEGORY_PHASE
import io.github.nolte.kamerplanter.core.network.CATEGORY_WATERING_FORECAST
import io.github.nolte.kamerplanter.core.network.CalendarEntry
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * What stands on which day of [month]; a day without anything is missing.
 *
 * Everything stands on the day it starts, a phase included: shown for as long as it lasts, it
 * would mark every day for months (R9).
 */
fun List<CalendarEntry>.onDaysOf(
    month: YearMonth,
    today: LocalDate,
    zone: ZoneId,
    hidden: Set<String> = emptySet(),
): Map<LocalDate, List<CalendarRow>> = filterNot { it.category in hidden }
    .groupBy { it.day(zone) }
    .filterKeys { YearMonth.from(it) == month }
    .mapValues { (day, entries) -> entries.filterNot { it.isForecast && day < today }.asRows(isAhead = day > today) }
    .filterValues { it.isNotEmpty() }

/** The day it stands on: as the instance wrote it for a whole day, the phone's for a time (R8). */
fun CalendarEntry.day(zone: ZoneId): LocalDate = start.dayIn(if (isAllDay) ZoneOffset.UTC else zone)

/** The day it ends, read the same way; `null` where the instance names no end. */
fun CalendarEntry.lastDay(zone: ZoneId): LocalDate? = end?.dayIn(if (isAllDay) ZoneOffset.UTC else zone)

private fun List<CalendarEntry>.asRows(isAhead: Boolean): List<CalendarRow> {
    // Stable: entries of a whole day keep the instance's order.
    val sorted = sortedWith(compareBy({ !it.isAllDay }, { if (it.isAllDay) Instant.EPOCH else it.start }))
    val forecasts = sorted.filter { it.isForecast }
    val rows = sorted.filterNot { it.isForecast && forecasts.size > 1 }
        .map { CalendarRow.Entry(it, isExpected = isAhead && it.category == CATEGORY_PHASE) }
    // For a whole day like its parts, hence first.
    return if (forecasts.size > 1) listOf(CalendarRow.Forecasts(forecasts)) + rows else rows
}

private val CalendarEntry.isForecast: Boolean get() = category == CATEGORY_WATERING_FORECAST

private fun Instant.dayIn(zone: ZoneId): LocalDate = atZone(zone).toLocalDate()
