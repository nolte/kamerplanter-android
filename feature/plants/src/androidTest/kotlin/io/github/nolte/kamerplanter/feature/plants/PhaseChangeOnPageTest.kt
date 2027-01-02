package io.github.nolte.kamerplanter.feature.plants

import android.Manifest
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import io.github.nolte.kamerplanter.core.connection.Connection
import io.github.nolte.kamerplanter.core.connection.FakeConnectionStore
import io.github.nolte.kamerplanter.core.connection.InMemoryCredentialStore
import io.github.nolte.kamerplanter.core.connection.TenantRole
import io.github.nolte.kamerplanter.core.network.AuthenticatedImageClient
import io.github.nolte.kamerplanter.core.network.PhaseTarget
import io.github.nolte.kamerplanter.core.network.PhaseTargets
import io.github.nolte.kamerplanter.core.network.PlantDataChanges
import io.github.nolte.kamerplanter.core.network.PlantPhase
import io.github.nolte.kamerplanter.core.network.PlantPhases
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

/** The way from a plant's page through the dialogue to the instance, and who is shown it. */
@RunWith(JUnit4::class)
class PhaseChangeOnPageTest {

    @get:Rule(order = 0)
    val permissionRule: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)

    @get:Rule(order = 1)
    val composeRule = createComposeRule()

    private val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
    private val phases = FakePhasesClient(
        PhaseTargets(path = listOf(PhaseTarget("e5", "moon_rest", "Moon rest", "Mondruhe", typicalDays = null))),
    )

    private fun showPage(role: TenantRole, history: List<PlantPhase> = emptyList()) {
        val store = FakeConnectionStore(
            Connection.ApiKey(baseUrl = "https://x", tenantSlug = "demo", keyHint = "…x", tenantRole = role),
        )
        val model = PlantDetailViewModel(
            imageClient = AuthenticatedImageClient(OkHttpClient(), InMemoryCredentialStore(), store),
            sources = PlantPageSources(
                page = FakePageClient(phases = PlantPhases(history = history)),
                actions = FakeActionsClient(emptyList()),
                detections = QuietDetectionClient(),
            ),
            camera = FakeCamera(),
            changes = PlantDataChanges(),
            connections = store,
            savedStateHandle = SavedStateHandle(mapOf(PlantDetailViewModel.PLANT_KEY_ARG to "p1")),
        )
        composeRule.setContent {
            PlantDetailScreen(
                onBack = {},
                onDetectPests = {},
                viewModel = model,
                phases = phaseDialogs(phases),
            )
        }
    }

    private fun press(text: String) = composeRule.onNodeWithText(text).performClick()

    @Test
    fun aGrowerChangesThePhaseFromThePage() {
        showPage(TenantRole.GROWER)
        composeRule.scrollPageTo(resources.getString(R.string.plants_phase_change))

        press(resources.getString(R.string.plants_phase_change))
        press("Moon rest")
        press(resources.getString(R.string.plants_phase_confirm))

        composeRule.onNodeWithText(resources.getString(R.string.plants_phase_change_done)).assertIsDisplayed()
        assertEquals(listOf("e5, manual, false"), phases.changed)
    }

    private fun openMenu(phase: Int) {
        val label = resources.getString(R.string.plants_phase_entry_actions, resources.getString(phase))
        composeRule.scrollPageTo(resources.getString(R.string.plants_phase_change))
        composeRule.onNodeWithContentDescription(label).performClick()
    }

    @Test
    fun aLeadDeletesTheRunningPhaseKnowingWhatFollows() {
        showPage(TenantRole.LEAD, HISTORY)
        openMenu(R.string.phase_name_vegetative)
        press(resources.getString(R.string.plants_entry_delete))

        composeRule.onNodeWithText(resources.getString(R.string.plants_phase_delete_running)).assertIsDisplayed()
        press(resources.getString(R.string.plants_entry_delete))

        composeRule.onNodeWithText(resources.getString(R.string.plants_phase_delete_done)).assertIsDisplayed()
        assertEquals(listOf("delete h2"), phases.changed)
    }

    @Test
    fun aGrowerChangesDatesAndDeletesNothing() {
        showPage(TenantRole.GROWER, HISTORY)
        openMenu(R.string.phase_name_seedling)
        composeRule.onNodeWithText(resources.getString(R.string.plants_entry_delete)).assertDoesNotExist()
        press(resources.getString(R.string.plants_phase_dates_edit))

        composeRule.onNodeWithText(resources.getString(R.string.plants_phase_start)).assertIsDisplayed()
        composeRule.onNodeWithText(resources.getString(R.string.plants_phase_end)).assertIsDisplayed()
        composeRule.onNodeWithText(resources.getString(R.string.plants_note_save)).assertIsNotEnabled()
    }

    /** Through the real picker: it counts in UTC days, and the phase lies in the reader's. */
    @Test
    fun theDayIsPickedAndTheTimeStays() {
        showPage(TenantRole.GROWER, HISTORY)
        openMenu(R.string.phase_name_seedling)
        press(resources.getString(R.string.plants_phase_dates_edit))

        val start = resources.getString(R.string.plants_phase_start)
        composeRule.onAllNodesWithContentDescription("$start: ", substring = true)[0].performClick()
        composeRule.onNode(hasText("November 12", substring = true) and hasClickAction()).performClick()
        press(resources.getString(R.string.plants_add_date_confirm))
        press(resources.getString(R.string.plants_note_save))

        composeRule.onNodeWithText(resources.getString(R.string.plants_phase_dates_done)).assertIsDisplayed()
        assertEquals(listOf("dates h1, 2026-11-12T12:34:56Z, null"), phases.changed)
    }

    @Test
    fun anUndoneEntryHasNoMenu() {
        val undone = PlantPhase(name = "flowering", startedAt = null, isUndone = true, key = "h3")
        showPage(TenantRole.LEAD, HISTORY + undone)
        composeRule.scrollPageTo(resources.getString(R.string.plants_phase_change))

        val menus = resources.getString(R.string.plants_phase_entry_actions, "")
        composeRule.onAllNodesWithContentDescription(menus, substring = true).assertCountEquals(2)
    }

    @Test
    fun aViewerSeesThePhasesAndNoChange() {
        showPage(TenantRole.VIEWER)
        composeRule.scrollPageTo(resources.getString(R.string.plants_section_phase_empty))

        composeRule.onNodeWithText(resources.getString(R.string.plants_phase_change)).assertDoesNotExist()
    }

    @Test
    fun aViewerReadsTheHistoryWithoutMenus() {
        showPage(TenantRole.VIEWER, HISTORY)
        composeRule.scrollPageTo(resources.getString(R.string.phase_name_seedling), substring = true)

        val menus = resources.getString(R.string.plants_phase_entry_actions, "")
        composeRule.onAllNodesWithContentDescription(menus, substring = true).assertCountEquals(0)
    }
}

private val HISTORY = listOf(
    PlantPhase(name = "vegetative", startedAt = "2026-11-20T12:34:56Z", key = "h2"),
    PlantPhase(
        name = "seedling",
        startedAt = "2026-11-05T12:34:56Z",
        endedAt = "2026-11-20T12:34:56Z",
        key = "h1",
    ),
)
