package io.github.nolte.kamerplanter.feature.plants.calendar

import io.github.nolte.kamerplanter.core.network.CalendarEntry
import java.time.LocalDate
import java.time.YearMonth

/** What the calendar shows: a place in time, and what is known about its month. */
data class CalendarState(
    val month: YearMonth,
    val selected: LocalDate,
    val today: LocalDate,
    val content: CalendarContent = CalendarContent.Loading,
    /** The user asked again, and what is on the screen stays until the answer is there. */
    val isRefreshing: Boolean = false,
    /** The entry whose details are open. */
    val opened: CalendarEntry? = null,
)

sealed interface CalendarContent {

    data object Loading : CalendarContent

    data object NotConnected : CalendarContent

    /** [credentialRejected] separates the one failure a retry cannot fix, as on "Today". */
    data class Failed(val credentialRejected: Boolean) : CalendarContent

    data class Days(
        /** What stands on which day of the month; a day without anything to show is missing. */
        val rows: Map<LocalDate, List<CalendarRow>>,
        /** The categories to choose from: those of the month, and every hidden one (R21). */
        val categories: List<CategoryChoice> = emptyList(),
        /** The days that are empty only because of the filter. */
        val filteredDays: Set<LocalDate> = emptySet(),
    ) : CalendarContent
}

data class CategoryChoice(val category: String, val isVisible: Boolean)
