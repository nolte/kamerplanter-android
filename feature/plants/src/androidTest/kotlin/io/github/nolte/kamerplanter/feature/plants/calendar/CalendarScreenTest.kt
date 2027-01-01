package io.github.nolte.kamerplanter.feature.plants.calendar

import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import io.github.nolte.kamerplanter.core.network.CATEGORY_PHASE
import io.github.nolte.kamerplanter.core.network.CATEGORY_WATERING_FORECAST
import io.github.nolte.kamerplanter.core.network.CalendarEntry
import io.github.nolte.kamerplanter.feature.plants.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

/** The calendar as it is rendered: marks, the day list, and what a screen reader hears of a day. */
@RunWith(JUnit4::class)
class CalendarScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val locale = context.resources.configuration.locales[0]
    private val today = LocalDate.of(2027, 2, 10)
    private val calls = mutableListOf<String>()
    private var state by mutableStateOf(CalendarState(YearMonth.from(today), selected = today, today = today))

    private fun show(content: CalendarContent, selected: LocalDate = today, height: Dp = Dp.Unspecified) {
        state = state.copy(content = content, selected = selected)
        composeRule.setContent {
            CalendarView(
                modifier = Modifier.height(height),
                state = state,
                actions = CalendarActions(
                    onPreviousMonth = { calls += "previous" },
                    onNextMonth = { calls += "next" },
                    onToday = { calls += "today" },
                    onSelect = { calls += "$it" },
                    onOpen = { state = state.copy(opened = it) },
                    onClose = { state = state.copy(opened = null) },
                    onToggle = { calls += "toggle $it" },
                    onRefresh = { calls += "refresh" },
                    onRetry = { calls += "retry" },
                    onOpenSettings = { calls += "settings" },
                    onOpenPlant = { calls += it },
                ),
            )
        }
    }

    @Test
    fun theMonthStandsAsAGridWithTodaySelectedAndItsEntriesBeneath() {
        show(days(today to listOf(CalendarRow.Entry(entry("Check the roots")))))

        composeRule.onNodeWithText(state.month.label(locale)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(describe(today, isToday = true, count = 1)).assertIsSelected()
        scrollTo("Check the roots")
        composeRule.onNodeWithText(text(R.string.calendar_category_custom), substring = true).assertIsDisplayed()
        // The days of this month and no others.
        (1..28).filter { it != today.dayOfMonth }.forEach {
            composeRule.onAllNodesWithContentDescription(describe(today.withDayOfMonth(it))).assertCountEquals(1)
        }
    }

    @Test
    fun aDaySaysHowManyEntriesItHasAndIsSelectedByATap() {
        val day = LocalDate.of(2027, 2, 3)
        show(days(day to listOf(CalendarRow.Entry(entry("a")), CalendarRow.Forecasts(List(3) { forecast("p$it") }))))

        composeRule.onNodeWithContentDescription(describe(day, count = 4)).performClick()

        assertEquals(listOf("$day"), calls)
    }

    @Test
    fun aSelectedDayWithoutEntriesSaysSo() {
        show(days())
        scrollTo(text(R.string.calendar_day_empty))
    }

    @Test
    fun aChipForEachCategoryHidesItOrBringsItBack() {
        show(
            CalendarContent.Days(
                rows = mapOf(today to listOf(CalendarRow.Entry(entry("Chore")))),
                categories = listOf(CategoryChoice("harvest", false), CategoryChoice("moon_phase", true)),
            ),
        )
        composeRule.onNodeWithText("moon_phase").assertIsSelected().performClick()
        composeRule.onNodeWithText(text(R.string.calendar_category_harvest)).assertIsNotSelected().performClick()
        assertEquals(listOf("toggle moon_phase", "toggle harvest"), calls)
    }

    @Test
    fun whatIsEmptyOnlyBecauseOfTheFilterSaysSo() {
        val other = today.plusDays(1)
        val chore = other to listOf<CalendarRow>(CalendarRow.Entry(entry("Chore")))
        show(CalendarContent.Days(rows = mapOf(chore), filteredDays = setOf(today)))
        scrollTo(text(R.string.calendar_day_filtered))

        state = state.copy(content = CalendarContent.Days(rows = emptyMap(), filteredDays = setOf(other)))
        scrollTo(text(R.string.calendar_month_filtered))

        state = state.copy(content = CalendarContent.Days(rows = mapOf(chore), filteredDays = setOf(other)))
        scrollTo(text(R.string.calendar_day_empty))
    }

    @Test
    fun oneControlLeadsBackToTodayAndTwoTurnTheMonth() {
        show(days())
        composeRule.onNodeWithText(text(R.string.calendar_today)).performClick()
        composeRule.onNodeWithContentDescription(text(R.string.calendar_previous_month)).performClick()
        composeRule.onNodeWithContentDescription(text(R.string.calendar_next_month)).performClick()
        assertEquals(listOf("today", "previous", "next"), calls)
    }

    @Test
    fun severalForecastsUnfoldIntoTheirPlants() {
        show(days(today to listOf(CalendarRow.Forecasts(listOf(forecast("Basil"), forecast("Mint"))))), height = 200.dp)
        val summary = context.resources.getQuantityString(R.plurals.calendar_forecasts, 2, 2)
        scrollTo(summary)
        composeRule.onNodeWithText("Basil").assertDoesNotExist()

        composeRule.onNodeWithText(summary).performClick()
        scrollTo("Mint")

        // Another day begins folded, also where the row was off the screen while the day changed.
        composeRule.onNode(hasScrollToNodeAction()).performScrollToIndex(0)
        composeRule.onNodeWithText("Mint").assertDoesNotExist()
        val tomorrow = today.plusDays(1)
        state = state.copy(
            selected = tomorrow,
            content = days(tomorrow to listOf(CalendarRow.Forecasts(listOf(forecast("Fern"), forecast("Moss"))))),
        )
        scrollTo(summary)
        composeRule.onNodeWithText("Fern").assertDoesNotExist()
    }

    @Test
    fun aPhaseAheadIsCalledExpectedAndAnUnknownCategoryKeepsItsName() {
        val phase = entry("Flowering").copy(category = CATEGORY_PHASE, plantNames = listOf("Basil"))
        show(
            days(
                today to listOf(
                    CalendarRow.Entry(phase, isExpected = true),
                    CalendarRow.Entry(entry("Odd one").copy(category = "moon_phase")),
                ),
            ),
        )
        scrollTo("Flowering")
        composeRule.onNodeWithText(text(R.string.calendar_expected), substring = true).assertExists()
        scrollTo("Odd one")
        composeRule.onNodeWithText("moon_phase", substring = true).assertIsDisplayed()
    }

    @Test
    fun aFailedLoadOffersToTryAgainAndMarksNoDay() {
        show(CalendarContent.Failed(credentialRejected = false))

        scrollTo(text(R.string.calendar_failed_title))
        composeRule.onNodeWithContentDescription(describe(today, isToday = true)).assertExists()
        scrollTo(text(R.string.plants_failed_retry))
        composeRule.onNodeWithText(text(R.string.plants_failed_retry)).performClick()
        assertEquals(listOf("retry"), calls)
    }

    @Test
    fun noConnectionAndARefusedCredentialLeadToSettingsWithoutARetry() {
        show(CalendarContent.NotConnected)
        composeRule.onNodeWithText(text(R.string.calendar_not_connected_body)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.plants_not_connected_action)).performClick()

        state = state.copy(content = CalendarContent.Failed(credentialRejected = true))
        composeRule.onNodeWithText(text(R.string.plants_rejected_title)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.plants_failed_retry)).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.plants_not_connected_action)).performClick()
        assertEquals(listOf("settings", "settings"), calls)
    }

    @Test
    fun anEntryOpensWithItsDescriptionAndTimeAndLeadsToItsPlant() {
        val at = today.atTime(14, 5).atZone(ZoneId.systemDefault()).toInstant()
        val watering = entry("Basil: Watering").copy(
            description = "0.5 l",
            category = "feeding",
            start = at,
            isAllDay = false,
            plantKey = "p1",
            plantNames = listOf("Basil"),
        )
        show(days(today to listOf(CalendarRow.Entry(watering))))
        scrollTo("Basil")
        composeRule.onNodeWithText("Basil").performClick()

        composeRule.onNodeWithText("0.5 l").assertIsDisplayed()
        inSheet("Basil").assertIsDisplayed()
        inSheet(text(R.string.calendar_category_feeding)).assertIsDisplayed()
        composeRule.onNodeWithText("${today.fullLabel(locale)} · ${watering.timeLabel(context)}").assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.message_open_plant)).performClick()

        assertEquals(listOf("p1"), calls)
        composeRule.onNodeWithText("0.5 l").assertDoesNotExist()
    }

    @Test
    fun anEntryOfAWholeDayNamesNoTimeAndWithoutAPlantNoWayToOne() {
        show(days(today to listOf(CalendarRow.Entry(entry("Check the roots")))))
        scrollTo("Check the roots")
        composeRule.onNodeWithText("Check the roots").performClick()

        composeRule.onNodeWithText(today.fullLabel(locale)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.message_open_plant)).assertDoesNotExist()
    }

    @Test
    fun aPhaseNamesItsEndAndCallsItExpectedUntilThen() {
        fun phase(name: String, end: LocalDate?) = entry(name).copy(
            category = CATEGORY_PHASE,
            end = end?.atStartOfDay()?.toInstant(ZoneOffset.UTC),
        )
        val ahead = today.plusDays(9)
        val over = today.minusDays(1)
        val phases = listOf(
            phase("Endless", null),
            phase("Running", ahead),
            phase("Last day", today),
            phase("Over", over),
        )
        show(days(today to phases.map { CalendarRow.Entry(it) }))
        val expected = context.getString(R.string.calendar_ends_expected, ahead.fullLabel(locale))
        val ended = context.getString(R.string.calendar_ended, over.fullLabel(locale))
        val endsToday = text(R.string.calendar_ends_today)

        val lines = mapOf("Endless" to null, "Running" to expected, "Last day" to endsToday, "Over" to ended)
        lines.forEach { (name, line) ->
            scrollTo(name)
            composeRule.onNodeWithText(name).performClick()
            composeRule.onNodeWithText(today.fullLabel(locale)).assertIsDisplayed()
            listOf(expected, endsToday, ended).forEach {
                if (it == line) {
                    composeRule.onNodeWithText(it).assertIsDisplayed()
                } else {
                    composeRule.onNodeWithText(it).assertDoesNotExist()
                }
            }
            // Not the Back key: it reaches the sheet only once its window has the focus.
            composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss))
                .performSemanticsAction(SemanticsActions.Dismiss)
            composeRule.waitUntil(5_000) { state.opened == null }
        }
    }

    @Test
    fun aPhaseAheadIsExpectedInItsDetailsToo() {
        val tomorrow = today.plusDays(1)
        val phase = entry("Flowering").copy(
            category = CATEGORY_PHASE,
            start = tomorrow.atStartOfDay().toInstant(ZoneOffset.UTC),
        )
        state = state.copy(opened = phase)
        show(days())

        composeRule.onNodeWithText("${tomorrow.fullLabel(locale)} · ${text(R.string.calendar_expected)}")
            .assertIsDisplayed()
    }

    @Test
    fun coloursFollowTheThemeAndAnUnknownCategoryStaysNeutral() {
        val seen = mutableMapOf<String, Color>()
        composeRule.setContent {
            mapOf("light" to lightColorScheme(), "dark" to darkColorScheme()).forEach { (name, scheme) ->
                MaterialTheme(colorScheme = scheme) {
                    seen["$name known"] = categoryColor("pruning")
                    seen["$name unknown"] = categoryColor("moon_phase")
                }
            }
        }
        composeRule.waitForIdle()

        val pruning = CATEGORIES.getValue("pruning")
        assertEquals(
            mapOf(
                "light known" to pruning.onLight,
                "light unknown" to lightColorScheme().onSurfaceVariant,
                "dark known" to pruning.onDark,
                "dark unknown" to darkColorScheme().onSurfaceVariant,
            ),
            seen,
        )
    }

    @Test
    fun pastEntriesAreSubduedAgainstTodays() {
        val yesterday = today.minusDays(1)
        val rows = listOf(CalendarRow.Entry(entry("Chore")))
        show(days(today to rows, yesterday to rows))
        scrollTo("Chore")
        val current = colorOf("Chore")

        state = state.copy(selected = yesterday)
        scrollTo("Chore")

        assertNotEquals(current, colorOf("Chore"))
    }

    /** The list lies in a window of its own behind the sheet and may say the same. */
    private fun inSheet(text: String) =
        composeRule.onNode(hasText(text) and hasAnySibling(hasText(text(R.string.message_open_plant))))

    private fun colorOf(text: String): Color {
        val results = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single().layoutInput.style.color
    }

    private fun scrollTo(text: String) {
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
        composeRule.onNodeWithText(text).assertIsDisplayed()
    }

    private fun describe(day: LocalDate, isToday: Boolean = false, count: Int = 0) = listOfNotNull(
        day.longLabel(locale),
        text(R.string.calendar_today).takeIf { isToday },
        context.resources.getQuantityString(R.plurals.calendar_entries, count, count).takeIf { count > 0 },
    ).joinToString()

    private fun text(id: Int) = context.getString(id)

    private fun days(vararg rows: Pair<LocalDate, List<CalendarRow>>) = CalendarContent.Days(mapOf(*rows))

    private fun forecast(plant: String) =
        entry("$plant: Watering").copy(category = CATEGORY_WATERING_FORECAST, plantNames = listOf(plant))

    private fun entry(title: String) = CalendarEntry(
        id = title,
        title = title,
        description = "",
        category = "custom",
        start = today.atStartOfDay().toInstant(ZoneOffset.UTC),
        end = null,
        isAllDay = true,
        plantKey = null,
        plantNames = emptyList(),
    )
}
