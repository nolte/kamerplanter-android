package io.github.nolte.kamerplanter.feature.plants

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import io.github.nolte.kamerplanter.core.network.CurrentPhase
import io.github.nolte.kamerplanter.core.network.PhaseChangeOutcome
import io.github.nolte.kamerplanter.core.network.PhaseTarget
import io.github.nolte.kamerplanter.core.network.PhaseTargets
import io.github.nolte.kamerplanter.core.network.PlantPhase
import io.github.nolte.kamerplanter.core.network.PlantPhases
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

/** The phase dialogue and the phase section as they are rendered. */
@RunWith(JUnit4::class)
class PhaseChangeDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val calls = mutableListOf<String>()

    private val flowering = PhaseTarget("e3", "flowering", "Flowering", "Blüte", typicalDays = 60)
    private val ownPhase = PhaseTarget("e5", "moon_rest", "Moon rest", "Mondruhe", typicalDays = null)
    private val bolting = PhaseTarget("e9", "bolting", "Bolting", "Schossen", typicalDays = 10)

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private fun show(state: PhaseChangeState) {
        val browser = object : UriHandler {
            override fun openUri(uri: String) {
                calls += uri
            }
        }
        composeRule.setContent {
            CompositionLocalProvider(LocalUriHandler provides browser) {
                PhaseChangeDialog(
                    state = state.copy(isOpen = true),
                    actions = PhaseChangeActions(
                        onSelect = { calls += "select ${it.key}" },
                        onReason = { calls += "reason $it" },
                        onCorrection = { calls += "correction $it" },
                        onRetry = { calls += "retry" },
                        onConfirm = { calls += "confirm" },
                        onDismiss = { calls += "dismiss" },
                    ),
                )
            }
        }
    }

    private fun loaded(targets: PhaseTargets) = PhaseChangeState(targets = SectionState.Loaded(targets))

    @Test
    fun aPhaseIsChosenByItsNameAndConfirmedOnlyThen() {
        show(loaded(PhaseTargets(path = listOf(flowering, ownPhase))))

        composeRule.onNodeWithText(text(R.string.plants_phase_confirm)).assertIsNotEnabled()
        composeRule.onNodeWithText(context.resources.getQuantityString(R.plurals.plants_phase_days, 60, 60))
            .assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.phase_name_flowering)).performClick()
        composeRule.onNodeWithText("Moon rest").assertIsDisplayed()

        assertEquals(listOf("select e3"), calls)
    }

    @Test
    fun boltingSaysWhatItEndsBeforeItIsChosen() {
        show(loaded(PhaseTargets(path = listOf(flowering), prematureBolting = bolting)))

        composeRule.onNodeWithText(text(R.string.plants_phase_bolting_hint)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.plants_phase_bolting)).performClick()

        assertEquals(listOf("select e9"), calls)
    }

    @Test
    fun aCorrectionIsNamedOnTheButton() {
        show(
            loaded(PhaseTargets(path = listOf(flowering))).copy(selectedKey = flowering.key, isCorrection = true),
        )

        composeRule.onNodeWithText(text(R.string.plants_phase_correct_hint)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.plants_phase_confirm_correction)).performClick()
        composeRule.onNodeWithText(text(R.string.plants_phase_correct)).performScrollTo().performClick()

        assertEquals(listOf("confirm", "correction false"), calls)
    }

    @Test
    fun aBoltedPlantIsOfferedNoChange() {
        show(loaded(PhaseTargets(path = listOf(flowering), isOffPath = true)))

        composeRule.onNodeWithText(text(R.string.plants_phase_off_path)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.plants_phase_confirm)).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.phase_name_flowering)).assertDoesNotExist()
    }

    @Test
    fun aSpeciesWithoutPhasesSaysSo() {
        show(loaded(PhaseTargets()))

        composeRule.onNodeWithText(text(R.string.plants_phase_targets_empty)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.plants_phase_confirm)).assertDoesNotExist()
    }

    @Test
    fun phasesThatCouldNotBeReadAreNotAnEmptyList() {
        show(PhaseChangeState(targets = SectionState.Failed("HTTP 500")))

        composeRule.onNodeWithText(text(R.string.plants_phase_targets_failed)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.plants_failed_retry)).performClick()

        assertEquals(listOf("retry"), calls)
    }

    @Test
    fun aPlantOwnedByARunLeadsToTheRun() {
        show(
            loaded(PhaseTargets(path = listOf(flowering)))
                .copy(refusal = PhaseChangeOutcome.RunOwned("https://garden.example/run")),
        )

        composeRule.onNodeWithText(text(R.string.plants_phase_run_owned)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.plants_phase_open_run)).performClick()

        assertEquals(listOf("https://garden.example/run"), calls)
    }

    /** The list is longer than any phone, and the reader stands at its end when it is refused. */
    @Test
    fun aRefusalIsOnScreenHoweverLongTheListIs() {
        val many = List(30) { PhaseTarget("k$it", "own_$it", "Own $it", null, typicalDays = null) }
        var state by mutableStateOf(loaded(PhaseTargets(path = many)))
        composeRule.setContent { PhaseChangeDialog(state, NO_ACTIONS) }
        composeRule.onNodeWithText("Own 29").performScrollTo()

        state = state.copy(refusal = PhaseChangeOutcome.Failed("Backward transition not allowed."))

        composeRule.onNodeWithText("Backward transition not allowed.").assertIsDisplayed()
    }

    @Test
    fun theHarvestIsAheadOpenOrOverdue() {
        var phase by mutableStateOf(CurrentPhase("harvest", 1, null, "2999-01-01", isHarvestOpen = false))
        composeRule.setContent { Phases(standing = null, phases = PlantPhases(current = phase)) }
        fun isShown(wording: Int) =
            composeRule.onNodeWithText(text(wording, "").trim(), substring = true).assertIsDisplayed()

        isShown(R.string.plants_phase_harvest_expected)
        phase = phase.copy(expectedHarvestOn = "2020-01-01", isHarvestOpen = true)
        isShown(R.string.plants_phase_harvest_open)
        phase = phase.copy(isHarvestOpen = false)
        composeRule.onNodeWithText(text(R.string.plants_phase_harvest_due, "|").substringAfter("|"), substring = true)
            .assertIsDisplayed()
    }

    /** After a change the plant can still be the older of the two answers. */
    @Test
    fun theRunningPhaseIsTheOneItsDaysBelongTo() {
        composeRule.setContent {
            Phases(
                standing = PlantPhase(name = "vegetative", startedAt = null),
                phases = PlantPhases(
                    current = CurrentPhase("flowering", 0, null, null, isHarvestOpen = false),
                ),
            )
        }

        composeRule.onNodeWithText(text(R.string.phase_name_flowering), substring = true).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.phase_name_vegetative), substring = true).assertDoesNotExist()
    }

    /** As after a harvest: the instance closes the entry, and the plant keeps phase and start. */
    @Test
    fun theStartComesFromThePlantWhereNoEntryIsOpen() {
        composeRule.setContent {
            Phases(
                standing = PlantPhase(name = "harvest", startedAt = "2026-08-03T10:00:00Z"),
                phases = PlantPhases(current = CurrentPhase("harvest", -1, null, null, isHarvestOpen = false)),
            )
        }

        composeRule.onNodeWithText("2026-08-03T10:00:00Z".asLocalDate(context), substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("-1", substring = true).assertDoesNotExist()
    }

    @Test
    fun theSectionNamesWhatComesNextAndWhatWasTakenBack() {
        composeRule.setContent {
            Phases(
                standing = PlantPhase(name = "vegetative", startedAt = null),
                phases = PlantPhases(
                    current = CurrentPhase(
                        "vegetative",
                        1,
                        "flowering",
                        expectedHarvestOn = null,
                        isHarvestOpen = false,
                    ),
                    history = listOf(
                        PlantPhase(name = "moon_rest", startedAt = null, reason = "manual", isUndone = true),
                    ),
                ),
            )
        }

        val oneDay = context.resources.getQuantityString(R.plurals.plants_phase_days, 1, 1)
        composeRule.onNodeWithText(text(R.string.phase_name_vegetative) + SEPARATOR + oneDay).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.plants_phase_next, text(R.string.phase_name_flowering)))
            .assertIsDisplayed()
        composeRule.onNodeWithText(
            listOf("moon_rest", text(R.string.plants_phase_undone), text(R.string.plants_phase_reason_manual))
                .joinToString(SEPARATOR),
        ).assertIsDisplayed()
    }
}

private val NO_ACTIONS = PhaseChangeActions({}, {}, {}, {}, {}, {})
