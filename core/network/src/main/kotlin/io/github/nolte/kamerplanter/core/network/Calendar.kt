package io.github.nolte.kamerplanter.core.network

import java.time.Instant
import java.time.YearMonth

/** One thing the instance has on its calendar. */
data class CalendarEntry(
    val id: String,
    /** The instance's own wording, in English; may be blank. */
    val title: String,
    val description: String,
    /** What the instance files it under; an open set (R14). */
    val category: String,
    val start: Instant,
    val end: Instant?,
    /** [start] then names a day and no time: the UTC date, in whatever zone it is read. */
    val isAllDay: Boolean,
    val plantKey: String?,
    /** The plants it is about, by name; empty on tasks, where only the title says it. */
    val plantNames: List<String>,
)

/** What has no category of its own; an entry that names none counts as one. */
const val CATEGORY_CUSTOM: String = "custom"

/** A growth phase. The only category whose entries have an end. */
const val CATEGORY_PHASE: String = "phase_transition"

/** Waterings done, with or without fertiliser. */
const val CATEGORY_WATERING: String = "feeding"

/** When the instance expects a watering; it also says so for days gone by. */
const val CATEGORY_WATERING_FORECAST: String = "watering_forecast"

/** The outcome of reading a month, in terms a screen can act on. */
sealed interface CalendarOutcome {

    /** In the order the instance listed them. */
    data class Loaded(val entries: List<CalendarEntry>) : CalendarOutcome

    /** The stored credential was refused — the connection needs re-establishing. */
    data object Unauthorized : CalendarOutcome

    /** Anything else: unreachable instance, server error, malformed answer. */
    data class Unavailable(val reason: String) : CalendarOutcome
}

/** Reads the instance's calendar. It offers no way to change it (R12). */
interface CalendarClient {

    /**
     * At least every entry of [month], whatever time zone the month is read in.
     *
     * Also some of the days around it, and phases that began long before and still last.
     */
    suspend fun loadMonth(month: YearMonth): CalendarOutcome
}
