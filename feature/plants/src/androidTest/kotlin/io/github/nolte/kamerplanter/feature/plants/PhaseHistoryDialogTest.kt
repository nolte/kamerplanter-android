package io.github.nolte.kamerplanter.feature.plants

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import io.github.nolte.kamerplanter.core.network.PhaseChangeOutcome
import io.github.nolte.kamerplanter.core.network.PlantPhase
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

/** What the dialogue about a history entry says before and after it is sent. */
@RunWith(JUnit4::class)
class PhaseHistoryDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val past = PlantPhase("seedling", "2026-11-05T12:00:00Z", "2026-11-20T12:00:00Z", key = "h1")
    private val running = PlantPhase("vegetative", "2026-11-20T12:00:00Z", key = "h2")
    private var state by mutableStateOf(PhaseHistoryState())

    private fun show(first: PhaseHistoryState) {
        state = first
        composeRule.setContent { PhaseHistoryDialog(state, PhaseHistoryActions({}, {}, {}, {})) }
    }

    private fun text(id: Int) = composeRule.onNodeWithText(context.getString(id))

    @Test
    fun eachDeletionSaysWhatBecomesOfThePlant() {
        show(PhaseHistoryState(PhaseHistoryTask.Delete(past, isOnly = false)))
        text(R.string.plants_phase_delete_past).assertIsDisplayed()

        state = PhaseHistoryState(PhaseHistoryTask.Delete(running, isOnly = false))
        text(R.string.plants_phase_delete_running).assertIsDisplayed()

        state = PhaseHistoryState(PhaseHistoryTask.Delete(running, isOnly = true))
        text(R.string.plants_phase_delete_only).assertIsDisplayed()
    }

    @Test
    fun anOutdatedEntryLeadsBackToTheHistory() {
        show(PhaseHistoryState(PhaseHistoryTask.Edit(past), refusal = PhaseChangeOutcome.Unanswered))
        text(R.string.plants_phase_entry_unanswered).assertIsDisplayed()

        state = state.copy(refusal = PhaseChangeOutcome.Conflict("x"))
        text(R.string.plants_phase_entry_conflict).assertIsDisplayed()
        text(R.string.plants_note_save).assertIsNotEnabled()
        text(R.string.plants_dismiss).assertIsDisplayed()
        val start = context.getString(R.string.plants_phase_start)
        composeRule.onAllNodesWithContentDescription(start, substring = true)[0].assertIsNotEnabled()
    }
}
