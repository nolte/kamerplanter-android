package io.github.nolte.kamerplanter.feature.plants.calendar

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import io.github.nolte.kamerplanter.core.network.CATEGORY_PHASE
import io.github.nolte.kamerplanter.core.network.CATEGORY_WATERING_FORECAST
import io.github.nolte.kamerplanter.core.network.CalendarEntry
import io.github.nolte.kamerplanter.feature.plants.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.time.LocalDate
import java.time.YearMonth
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
                    onRefresh = { calls += "refresh" },
                    onRetry = { calls += "retry" },
                    onOpenSettings = { calls += "settings" },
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
        composeRule.onNode(hasScrollAction()).performScrollToIndex(0)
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

    private fun scrollTo(text: String) {
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(text))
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
