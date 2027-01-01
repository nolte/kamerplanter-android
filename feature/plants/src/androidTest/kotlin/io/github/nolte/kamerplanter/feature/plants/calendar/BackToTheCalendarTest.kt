package io.github.nolte.kamerplanter.feature.plants.calendar

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.platform.app.InstrumentationRegistry
import io.github.nolte.kamerplanter.core.connection.Connection
import io.github.nolte.kamerplanter.core.connection.FakeConnectionStore
import io.github.nolte.kamerplanter.core.network.CalendarClient
import io.github.nolte.kamerplanter.core.network.CalendarEntry
import io.github.nolte.kamerplanter.core.network.CalendarOutcome
import io.github.nolte.kamerplanter.core.network.PlantDataChanges
import io.github.nolte.kamerplanter.feature.plants.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.UUID

/** From an entry to its plant and back, with the real screen on a real back stack. */
@RunWith(JUnit4::class)
class BackToTheCalendarTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val locale = context.resources.configuration.locales[0]

    private val filter = CalendarFilterStore(
        PreferenceDataStoreFactory.create { context.cacheDir.resolve("${UUID.randomUUID()}.preferences_pb") },
    )

    /** One entry on the fifth of every month. */
    private val calendar = object : CalendarClient {
        override suspend fun loadMonth(month: YearMonth) = CalendarOutcome.Loaded(
            listOf(
                CalendarEntry(
                    id = "$month",
                    title = "Chore of $month",
                    description = "",
                    category = "custom",
                    start = month.atDay(5).atStartOfDay().toInstant(ZoneOffset.UTC),
                    end = null,
                    isAllDay = true,
                    plantKey = "p1",
                    plantNames = emptyList(),
                ),
            ),
        )
    }

    private lateinit var back: OnBackPressedDispatcher

    @Test
    fun backFromThePlantFindsTheMonthAndDayLeft() {
        val next = YearMonth.now(Clock.systemUTC()).plusMonths(1)
        composeRule.setContent {
            back = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
            val navController = rememberNavController()
            NavHost(navController, startDestination = "calendar") {
                composable("calendar") {
                    CalendarScreen(
                        onOpenSettings = {},
                        onOpenPlant = { navController.navigate("plants/$it") },
                        viewModel = viewModel {
                            CalendarViewModel(
                                calendar = calendar,
                                filter = filter,
                                connections = FakeConnectionStore(Connection.ApiKey("https://x.example", "t", "k")),
                                changes = PlantDataChanges(),
                                clock = { Clock.systemUTC() },
                                place = createSavedStateHandle(),
                            )
                        },
                    )
                }
                composable("plants/{key}") { Text("plant " + it.arguments?.getString("key")) }
            }
        }
        composeRule.onNodeWithContentDescription(context.getString(R.string.calendar_next_month)).performClick()
        // The filter is read from a file, which the test rule does not wait for.
        val marked = context.resources.getQuantityString(R.plurals.calendar_entries, 1, 1)
        val target = hasContentDescription(next.atDay(5).longLabel(locale), substring = true)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(target and hasContentDescription(marked, substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        day(next.atDay(5)).performClick()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Chore of $next"))
        composeRule.onNodeWithText("Chore of $next").performClick()
        composeRule.onNodeWithText(context.getString(R.string.message_open_plant)).performClick()
        composeRule.onNodeWithText("plant p1").assertIsDisplayed()

        composeRule.runOnIdle { back.onBackPressed() }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("plant p1")).fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNode(hasScrollToNodeAction()).performScrollToIndex(0)

        composeRule.onNodeWithText(next.label(locale)).assertExists()
        day(next.atDay(5)).assertIsSelected()
        composeRule.onNodeWithText(context.getString(R.string.message_open_plant)).assertDoesNotExist()
    }

    private fun day(day: LocalDate) =
        composeRule.onNodeWithContentDescription(day.longLabel(locale), substring = true)
}
