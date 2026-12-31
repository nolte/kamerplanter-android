package io.github.nolte.kamerplanter.feature.plants.today

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import io.github.nolte.kamerplanter.core.network.CareAction
import io.github.nolte.kamerplanter.core.network.DueCare
import io.github.nolte.kamerplanter.feature.plants.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import io.github.nolte.kamerplanter.core.notifications.R as CareText

/**
 * What the Today tab has to get right on screen, rendered rather than reasoned about.
 *
 * The grouping and the reloads are covered off-device. What only a rendering can show is that
 * the states a user must tell apart arrive as different things, that an entry carries what it
 * is supposed to carry, and that a tap goes where it should.
 *
 * Strings come from resources, never from literals; plant names are data this test invents.
 */
@RunWith(JUnit4::class)
class TodayStatesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources

    private val opened = mutableListOf<String>()
    private var retries = 0
    private var settingsOpened = 0

    private val actions = TodayActions(
        onRetry = { retries++ },
        onRefresh = {},
        onOpenSettings = { settingsOpened++ },
        onOpenPlant = { opened += it },
        onDismissHint = { hintsDismissed++ },
    )
    private var hintsDismissed = 0

    /** Beside a list and beside "nothing due", but not beside a failure or a missing connection. */
    @Test
    fun theNotificationHintAppearsWithAnAnswerAndLeadsToTheSettings() {
        var state by mutableStateOf<TodayState>(TodayState.NotConnected)
        composeRule.setContent { TodayContent(state = state, actions = actions, isHintDue = true) }
        composeRule.onNodeWithText(text(R.string.today_hint_notifications)).assertDoesNotExist()

        state = TodayState.NothingDue()
        composeRule.onNodeWithText(text(R.string.today_hint_notifications)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.today_hint_open_settings)).performClick()
        assertEquals(1, settingsOpened)

        state = TodayState.Content(listOf(TodaySection(Urgency.OVERDUE, listOf(due("p1", "Late")))))
        composeRule.onNodeWithText("Late", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.today_hint_dismiss)).performClick()
        assertEquals(1, hintsDismissed)
    }

    private fun due(
        plantKey: String,
        name: String?,
        kind: String = "watering",
        urgency: String = "overdue",
        species: String? = null,
        dueDate: String? = null,
    ) = DueCare(plantKey, name, species, CareAction(kind, urgency, dueDate))

    private fun showChangeable(initial: TodayState): (TodayState) -> Unit {
        var state by mutableStateOf(initial)
        composeRule.setContent { TodayContent(state = state, actions = actions) }
        return { state = it }
    }

    private fun text(id: Int): String = resources.getString(id)

    @Test
    fun theThreeGroupsAreNamedAndOnlyThoseWithEntriesAppear() {
        val setState = showChangeable(
            TodayState.Content(
                listOf(
                    TodaySection(Urgency.OVERDUE, listOf(due("p1", "Late"))),
                    TodaySection(Urgency.DUE_TODAY, listOf(due("p2", "Now", urgency = "due_today"))),
                    TodaySection(Urgency.UPCOMING, listOf(due("p3", "Soon", urgency = "upcoming"))),
                ),
            ),
        )

        composeRule.onNodeWithText(text(R.string.today_section_overdue)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.today_section_due_today)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.today_section_upcoming)).assertIsDisplayed()

        setState(TodayState.Content(listOf(TodaySection(Urgency.UPCOMING, listOf(due("p3", "Soon"))))))

        composeRule.onNodeWithText(text(R.string.today_section_overdue)).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.today_section_due_today)).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.today_section_upcoming)).assertIsDisplayed()
    }

    @Test
    fun anEntryCarriesThePlantItsSpeciesAndTheTask() {
        showChangeable(
            TodayState.Content(
                listOf(
                    TodaySection(
                        Urgency.OVERDUE,
                        listOf(due("p1", "Thirsty", species = "Monstera deliciosa")),
                    ),
                ),
            ),
        )

        composeRule.onNodeWithText("Thirsty", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Monstera deliciosa", useUnmergedTree = true).assertIsDisplayed()
        composeRule
            .onNode(hasText(text(CareText.string.care_watering), substring = true), useUnmergedTree = true)
            .assertIsDisplayed()
    }

    /** What a newer instance may send must still be an entry a person can read. */
    @Test
    fun anUnknownTaskAndANamelessPlantStillRender() {
        showChangeable(
            TodayState.Content(
                listOf(
                    TodaySection(
                        Urgency.UPCOMING,
                        listOf(due("p1", name = null, kind = "leaf_polishing", urgency = "someday")),
                    ),
                ),
            ),
        )

        composeRule.onNodeWithText(text(R.string.today_unnamed_plant), useUnmergedTree = true).assertIsDisplayed()
        composeRule
            .onNode(hasText(text(CareText.string.care_other), substring = true), useUnmergedTree = true)
            .assertIsDisplayed()
    }

    /** The due date is the part that says how late; a view-model test cannot see it rendered. */
    @Test
    fun anEntryShowsItsDueDateAndOmitsWhatTheInstanceDidNotSend() {
        showChangeable(
            TodayState.Content(
                listOf(
                    TodaySection(
                        Urgency.OVERDUE,
                        listOf(due("p1", "Dated", dueDate = "2020-03-17"), due("p2", "Undated")),
                    ),
                ),
            ),
        )

        // The year is spelled out for a date not in this one, whatever the locale's order.
        composeRule
            .onNode(hasText("2020", substring = true), useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("Undated", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onAllNodes(hasText("2020", substring = true), useUnmergedTree = true).assertCountEquals(1)
    }

    /**
     * Two reminders the app cannot tell apart are still two rows — the contract does not
     * promise one reminder per plant and kind, and a list keyed on that pair would crash.
     */
    @Test
    fun twoRemindersOfTheSamePlantAndKindBothRender() {
        showChangeable(
            TodayState.Content(
                listOf(TodaySection(Urgency.OVERDUE, listOf(due("p1", "Twice"), due("p1", "Twice")))),
            ),
        )

        composeRule.onAllNodes(hasText("Twice"), useUnmergedTree = true).assertCountEquals(2)
    }

    @Test
    fun tappingAnEntryOpensItsPlant() {
        showChangeable(
            TodayState.Content(listOf(TodaySection(Urgency.OVERDUE, listOf(due("plant-7", "Thirsty"))))),
        )

        composeRule.onNodeWithText("Thirsty", useUnmergedTree = true).performClick()

        assertEquals(listOf("plant-7"), opened)
    }

    /**
     * Nothing due, not connected, credential refused, load failed: four sentences, and only
     * the last one offers a retry.
     */
    @Test
    fun theStatesWithoutAListDoNotReadTheSame() {
        val setState = showChangeable(TodayState.NothingDue())
        val nothingDue = text(R.string.today_nothing_due_title)
        val notConnected = text(R.string.plants_not_connected_title)
        val rejected = text(R.string.plants_rejected_title)
        val failed = text(R.string.today_failed_title)
        val retry = text(R.string.plants_failed_retry)
        val toSettings = text(R.string.plants_not_connected_action)

        composeRule.onNodeWithText(nothingDue).assertIsDisplayed()
        composeRule.onNodeWithText(retry).assertDoesNotExist()
        composeRule.onNodeWithText(toSettings).assertDoesNotExist()

        setState(TodayState.NotConnected)
        composeRule.onNodeWithText(notConnected).assertIsDisplayed()
        composeRule.onNodeWithText(nothingDue).assertDoesNotExist()
        composeRule.onNodeWithText(retry).assertDoesNotExist()
        composeRule.onNodeWithText(toSettings).performClick()

        setState(TodayState.Failed(credentialRejected = true))
        composeRule.onNodeWithText(rejected).assertIsDisplayed()
        composeRule.onNodeWithText(retry).assertDoesNotExist()
        composeRule.onNodeWithText(toSettings).performClick()

        setState(TodayState.Failed(credentialRejected = false))
        composeRule.onNodeWithText(failed).assertIsDisplayed()
        composeRule.onNodeWithText(toSettings).assertDoesNotExist()
        composeRule.onNodeWithText(retry).performClick()

        assertEquals(2, settingsOpened)
        assertEquals(1, retries)
    }
}
