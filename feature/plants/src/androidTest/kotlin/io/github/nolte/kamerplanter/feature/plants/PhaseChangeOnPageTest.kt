package io.github.nolte.kamerplanter.feature.plants

import android.Manifest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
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

    private fun showPage(role: TenantRole) {
        val store = FakeConnectionStore(
            Connection.ApiKey(baseUrl = "https://x", tenantSlug = "demo", keyHint = "…x", tenantRole = role),
        )
        val model = PlantDetailViewModel(
            imageClient = AuthenticatedImageClient(OkHttpClient(), InMemoryCredentialStore(), store),
            sources = PlantPageSources(
                page = FakePageClient(),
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
                phaseChange = phaseChangeModel(phases),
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

    @Test
    fun aViewerSeesThePhasesAndNoChange() {
        showPage(TenantRole.VIEWER)
        composeRule.scrollPageTo(resources.getString(R.string.plants_section_phase_empty))

        composeRule.onNodeWithText(resources.getString(R.string.plants_phase_change)).assertDoesNotExist()
    }
}
