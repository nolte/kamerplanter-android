package io.github.nolte.kamerplanter.feature.plants.calendar

import io.github.nolte.kamerplanter.core.network.CATEGORY_PHASE
import io.github.nolte.kamerplanter.core.network.CATEGORY_WATERING_FORECAST
import io.github.nolte.kamerplanter.core.network.CalendarEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

class CalendarMonthTest {

    private val january = YearMonth.of(2027, 1)
    private val today = january.atDay(15)
    private val berlin = ZoneId.of("Europe/Berlin")
    private val honolulu = ZoneId.of("Pacific/Honolulu")
    private val auckland = ZoneId.of("Pacific/Auckland")

    private fun List<CalendarEntry>.ids(
        zone: ZoneId = berlin,
        month: YearMonth = january,
        hidden: Set<String> = emptySet(),
    ): Map<LocalDate, List<String>> = onDaysOf(month, today, zone, hidden).mapValues { (_, rows) ->
        rows.map { row ->
            when (row) {
                is CalendarRow.Entry -> row.entry.id
                is CalendarRow.Forecasts -> row.entries.joinToString("+") { it.id }
            }
        }
    }

    // --- which day --------------------------------------------------------------------

    @Test
    fun `a whole day is the same day in every time zone`() {
        val task = listOf(entry("task", "2027-01-20T00:00:00Z"))

        listOf(honolulu, berlin, auckland).forEach {
            assertEquals(mapOf(january.atDay(20) to listOf("task")), task.ids(it))
        }
    }

    @Test
    fun `a time falls on the phone's day, also across the edge of the month`() {
        val watered = listOf(entry("late", "2027-01-31T23:30:00Z", isAllDay = false))

        assertEquals(mapOf(january.atDay(31) to listOf("late")), watered.ids(honolulu))
        assertEquals(emptyMap<LocalDate, Any>(), watered.ids(berlin))
        assertEquals(
            mapOf(LocalDate.of(2027, 2, 1) to listOf("late")),
            watered.ids(berlin, month = january.plusMonths(1)),
        )
    }

    @Test
    fun `days of the neighbouring months are left out`() {
        val around = listOf(entry("before", "2026-12-31T00:00:00Z"), entry("after", "2027-02-01T00:00:00Z"))

        assertEquals(emptyMap<LocalDate, Any>(), around.ids())
    }

    // --- phases -----------------------------------------------------------------------

    @Test
    fun `a phase stands on the day it begins and no other`() {
        val phases = listOf(
            entry("running", "2026-08-12T00:00:00Z", CATEGORY_PHASE, end = "2027-02-08T00:00:00Z"),
            entry("begins", "2027-01-10T08:24:28Z", CATEGORY_PHASE, end = "2027-03-01T08:24:28Z"),
        )

        assertEquals(mapOf(january.atDay(10) to listOf("begins")), phases.ids())
    }

    @Test
    fun `only a phase that begins after today is expected`() {
        val days = listOf(
            entry("today", "2027-01-15T00:00:00Z", CATEGORY_PHASE),
            entry("ahead", "2027-01-16T00:00:00Z", CATEGORY_PHASE),
            entry("task", "2027-01-16T00:00:00Z"),
        ).onDaysOf(january, today, berlin)

        val expected = days.values.flatten().filterIsInstance<CalendarRow.Entry>().filter { it.isExpected }
        assertEquals(listOf("ahead"), expected.map { it.entry.id })
    }

    // --- forecasts --------------------------------------------------------------------

    @Test
    fun `waterings forecast for the past are gone, those of today and later stay`() {
        val forecasts = (14..16).map { entry("f$it", "2027-01-${it}T09:00:00Z", CATEGORY_WATERING_FORECAST) }

        assertEquals(
            mapOf(today to listOf("f15"), today.plusDays(1) to listOf("f16")),
            forecasts.ids(),
        )
    }

    @Test
    fun `several forecasts of a day share a row, other past entries are kept`() {
        val entries = listOf(
            entry("old", "2027-01-02T00:00:00Z"),
            entry("task", "2027-01-20T00:00:00Z"),
            entry("f1", "2027-01-20T09:00:00Z", CATEGORY_WATERING_FORECAST),
            entry("f2", "2027-01-20T09:00:00Z", CATEGORY_WATERING_FORECAST),
            entry("single", "2027-01-21T09:00:00Z", CATEGORY_WATERING_FORECAST),
        )

        assertEquals(
            mapOf(
                january.atDay(2) to listOf("old"),
                january.atDay(20) to listOf("f1+f2", "task"),
                january.atDay(21) to listOf("single"),
            ),
            entries.ids(),
        )
    }

    // --- order and filter ---------------------------------------------------------------

    @Test
    fun `whole days come first in the instance's order, times follow by time`() {
        val entries = listOf(
            entry("evening", "2027-01-20T19:00:00Z", isAllDay = false),
            entry("b", "2027-01-20T09:00:00Z"),
            entry("morning", "2027-01-20T06:00:00Z", isAllDay = false),
            entry("a", "2027-01-20T00:00:00Z"),
        )

        assertEquals(listOf("b", "a", "morning", "evening"), entries.ids()[january.atDay(20)])
    }

    @Test
    fun `a hidden category leaves neither a row nor a day`() {
        val entries = listOf(
            entry("task", "2027-01-20T00:00:00Z"),
            entry("harvest", "2027-01-20T00:00:00Z", "harvest"),
            entry("alone", "2027-01-21T00:00:00Z", "harvest"),
        )

        assertEquals(mapOf(january.atDay(20) to listOf("task")), entries.ids(hidden = setOf("harvest")))
    }

    @Test
    fun `a phase ends on the day the instance wrote, in every time zone`() {
        val phase = entry("p", "2027-02-03T00:00:00Z", CATEGORY_PHASE, end = "2027-03-01T00:00:00Z")
        listOf("Pacific/Honolulu", "Europe/Berlin", "Pacific/Auckland").forEach {
            assertEquals(it, LocalDate.of(2027, 3, 1), phase.lastDay(ZoneId.of(it)))
        }
        assertNull(phase.copy(end = null).lastDay(ZoneOffset.UTC))
    }

    @Test
    fun `the month tells what the filter hides from what is not there`() {
        val entries = listOf(
            entry("task", "2027-02-03T00:00:00Z"),
            entry("moon", "2027-02-03T00:00:00Z", "moon_phase"),
            entry("harvest", "2027-02-20T00:00:00Z", "harvest"),
            // Of another month, and a forecast for a day gone by: nothing to filter.
            entry("pruning", "2027-03-01T00:00:00Z", "pruning"),
            entry("forecast", "2027-02-01T09:00:00Z", "watering_forecast"),
        )
        val month = YearMonth.of(2027, 2)

        val days = entries.asDays(month, LocalDate.of(2027, 2, 10), ZoneOffset.UTC, hidden = setOf("harvest", "ipm"))

        assertEquals(setOf(LocalDate.of(2027, 2, 3)), days.rows.keys)
        assertEquals(setOf(LocalDate.of(2027, 2, 20)), days.filteredDays)
        assertEquals(
            listOf("ipm" to false, "harvest" to false, "custom" to true, "moon_phase" to true),
            days.categories.map { it.category to it.isVisible },
        )
    }

    @Test
    fun `the weeks begin with the day the region begins with`() {
        val monday = YearMonth.of(2027, 2).weeks(DayOfWeek.MONDAY)
        assertEquals(4, monday.size)
        assertEquals(LocalDate.of(2027, 2, 1), monday.first().first())

        val sunday = YearMonth.of(2027, 2).weeks(DayOfWeek.SUNDAY)
        assertEquals(listOf(null, LocalDate.of(2027, 2, 1)), sunday.first().take(2))
        assertEquals(LocalDate.of(2027, 2, 28), sunday.last().first())
        assertEquals(5, sunday.size)
        assertEquals(setOf(7), sunday.map { it.size }.toSet())
    }

    private fun entry(
        id: String,
        start: String,
        category: String = "custom",
        end: String? = null,
        isAllDay: Boolean = true,
    ) = CalendarEntry(
        id = id,
        title = id,
        description = "",
        category = category,
        start = Instant.parse(start),
        end = end?.let(Instant::parse),
        isAllDay = isAllDay,
        plantKey = null,
        plantNames = emptyList(),
    )
}
