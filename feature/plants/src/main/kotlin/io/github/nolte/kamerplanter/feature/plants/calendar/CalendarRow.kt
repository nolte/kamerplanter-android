package io.github.nolte.kamerplanter.feature.plants.calendar

import io.github.nolte.kamerplanter.core.network.CalendarEntry

/** A row of the day list. */
sealed interface CalendarRow {

    data class Entry(
        val entry: CalendarEntry,
        /** A phase that has not begun; its day is the instance's estimate (R9). */
        val isExpected: Boolean = false,
    ) : CalendarRow

    /** Several waterings forecast for one day, which would bury the rest of it (R20). */
    data class Forecasts(val entries: List<CalendarEntry>) : CalendarRow
}
