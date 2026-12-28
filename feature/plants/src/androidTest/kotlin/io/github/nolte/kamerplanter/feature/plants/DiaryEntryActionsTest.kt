package io.github.nolte.kamerplanter.feature.plants

import android.Manifest
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import io.github.nolte.kamerplanter.core.connection.Connection
import io.github.nolte.kamerplanter.core.connection.FakeConnectionStore
import io.github.nolte.kamerplanter.core.connection.InMemoryCredentialStore
import io.github.nolte.kamerplanter.core.connection.TenantRole
import io.github.nolte.kamerplanter.core.network.AuthenticatedImageClient
import io.github.nolte.kamerplanter.core.network.DiaryEntry
import io.github.nolte.kamerplanter.core.network.PlantDataChanges
import okhttp3.OkHttpClient
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

/** Long enough for the page's sections to load off fakes, short enough to fail fast. */
private const val WAIT_FOR_PAGE_MILLIS = 5_000L

/**
 * The per-entry rule issue #12 calls out by name, checked where it can actually go wrong.
 *
 * > `can_request_analysis` is evaluated per entry, because it depends on authorship — in a
 * > shared garden one list legitimately mixes `true` and `false` rows. Never cache one verdict
 * > for the whole page.
 *
 * A screen that read the first entry's verdict and applied it to the page would look correct
 * in every single-entry test and in every view-model test, because the view model does hold
 * the right value per entry. It only shows up in a list that mixes the two — which is what
 * this renders.
 *
 * The second test covers the other half of the issue's delete criterion: the confirmation has
 * to say that the analysis goes with the entry, because the instance is the only place either
 * of them exists.
 */
@RunWith(JUnit4::class)
class DiaryEntryActionsTest {

    /** The page offers a diary photo, so it asks for CAMERA. Outermost, wrapping composition. */
    @get:Rule(order = 0)
    val permissionRule: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)

    @get:Rule(order = 1)
    val composeRule = createComposeRule()

    private val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources

    /** [role] is the one held in the connected tenant; `null` is a connection that never learned it. */
    private fun showPage(
        entries: List<DiaryEntry>,
        actions: FakeActionsClient,
        role: TenantRole? = null,
    ) {
        val store = FakeConnectionStore(
            Connection.ApiKey(
                baseUrl = "https://x",
                tenantSlug = "demo",
                keyHint = "…x",
                tenantRole = role,
            ),
        )
        val model = PlantDetailViewModel(
            imageClient = AuthenticatedImageClient(
                OkHttpClient(),
                InMemoryCredentialStore(),
                store,
            ),
            sources = PlantPageSources(
                page = FakePageClient(),
                actions = actions,
                detections = QuietDetectionClient(),
            ),
            camera = FakeCamera(),
            changes = PlantDataChanges(),
            connections = store,
            savedStateHandle = SavedStateHandle(
                mapOf(PlantDetailViewModel.PLANT_KEY_ARG to "p1"),
            ),
        )

        composeRule.setContent {
            PlantDetailScreen(onBack = {}, onDetectPests = {}, viewModel = model)
        }

        composeRule.waitUntil(timeoutMillis = WAIT_FOR_PAGE_MILLIS) {
            composeRule.onAllNodesWithText(entries.first().text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /**
     * The same mixed list for both halves of the claim, one menu opened per test.
     *
     * **Known limit, raised in pre-merge review and deliberately left:** the menus are reached
     * by index into "all menu buttons", which holds only while every row stays composed. Two
     * entries on this page do; a third, or a taller header, and the `LazyColumn` may recycle
     * the first row out from under index 1. Two attempts at addressing the button through its
     * row's text failed — `hasAnyDescendant` also matches the enclosing lazy list and hits both
     * menus, and `hasAnySibling` matches nothing, because the semantics tree merges nodes
     * rather than mirroring the composable nesting. Adding a third entry here means fixing
     * this first; the failure would be loud (wrong menu or an index error), not silent.
     *
     * Split rather than sequenced: closing a dropdown mid-test means either clicking one of
     * its own items — which acts — or reaching for back-press plumbing, and neither belongs in
     * an assertion about what the menu offered. The menus are addressed by position, because
     * at the moment of the click they look identical, which is the confusion under test.
     */
    private fun mixedAuthorship() = listOf(
        diaryEntry("d1", "I repotted it.", canRequestAnalysis = true),
        diaryEntry("d2", "Someone else wrote this.", canRequestAnalysis = false),
    )

    @Test
    fun theEntryTheInstanceSaysMayBeAnalysedOffersIt() {
        val entries = mixedAuthorship()
        showPage(entries, FakeActionsClient(entries))

        composeRule
            .onAllNodesWithContentDescription(resources.getString(R.string.plants_entry_actions))[0]
            .performClick()

        composeRule
            .onNodeWithText(resources.getString(R.string.plants_entry_analyse))
            .assertIsDisplayed()
    }

    /**
     * The one a page-wide verdict would break.
     *
     * Same list, same screen, second row — a screen that read the first entry's `true` and
     * applied it to the page passes every other test and fails this one.
     */
    @Test
    fun theEntryTheInstanceSaysMayNotBeAnalysedDoesNotOfferIt() {
        val entries = mixedAuthorship()
        showPage(entries, FakeActionsClient(entries))

        // Scrolled to first: the second entry sits below the fold on this page, and a menu
        // opened off-screen would make the assertion below pass for the wrong reason.
        composeRule.onNodeWithText(entries[1].text).performScrollTo()
        composeRule
            .onAllNodesWithContentDescription(resources.getString(R.string.plants_entry_actions))[1]
            .performClick()

        // The menu is open — the edit item proves it — and the analysis item is not in it.
        composeRule
            .onNodeWithText(resources.getString(R.string.plants_entry_edit))
            .assertIsDisplayed()
        composeRule
            .onNodeWithText(resources.getString(R.string.plants_entry_analyse))
            .assertDoesNotExist()
    }

    /** Deleting says what else goes: the instance holds the only copy of both. */
    @Test
    fun deletingAnEntryWarnsThatItsAnalysisGoesWithIt() {
        val entry = diaryEntry("d1", "I repotted it.")
        val actions = FakeActionsClient(listOf(entry))
        showPage(listOf(entry), actions)

        composeRule
            .onAllNodesWithContentDescription(resources.getString(R.string.plants_entry_actions))[0]
            .performClick()
        composeRule.onNodeWithText(resources.getString(R.string.plants_entry_delete)).performClick()

        composeRule
            .onNodeWithText(resources.getString(R.string.plants_entry_delete_body))
            .assertIsDisplayed()
    }

    // --- what the role is offered (#12) ----------------------------------------------------
    //
    // Every absence below is asserted next to a presence on the same surface. "The delete item
    // is not there" is also true of a menu that never opened and of a page that never loaded,
    // and neither of those is the claim.

    /**
     * The compose quick action, told apart from the diary section's heading by being clickable.
     *
     * By text alone the two are one node in English ("Diary entry" against "Diary") and two in
     * German, where both read "Tagebuch" — which is how these tests first failed on a device.
     */
    private val composeAction
        get() = hasText(resources.getString(R.string.plants_action_note)) and hasClickAction()

    private fun openMenuOf(entry: DiaryEntry) {
        composeRule.onNodeWithText(entry.text).performScrollTo()
        composeRule
            .onAllNodesWithContentDescription(resources.getString(R.string.plants_entry_actions))[0]
            .performClick()
    }

    /** A viewer reads the diary: no way to write an entry, and no menu on a row. */
    @Test
    fun aViewerIsOfferedNeitherComposeNorARowMenu() {
        val entry = diaryEntry("d1", "I repotted it.")
        showPage(listOf(entry), FakeActionsClient(listOf(entry)), role = TenantRole.VIEWER)

        // The quick actions are drawn — watering is there — and the diary one is not among them.
        composeRule
            .onNodeWithText(resources.getString(R.string.plants_action_water))
            .assertIsDisplayed()
        composeRule
            .onNode(composeAction)
            .assertDoesNotExist()

        // The entry itself is on screen, and has no menu: one with nothing in it is not drawn.
        composeRule.onNodeWithText(entry.text).performScrollTo().assertIsDisplayed()
        composeRule
            .onAllNodesWithContentDescription(resources.getString(R.string.plants_entry_actions))
            .assertCountEquals(0)
    }

    /**
     * The role takes away what the role decides, and nothing else: an entry the instance says
     * this reader may have analysed keeps its menu, holding that one item.
     */
    @Test
    fun aViewerStillReachesTheAnalysisTheInstanceOffers() {
        val entry = diaryEntry("d1", "I repotted it.", canRequestAnalysis = true)
        showPage(listOf(entry), FakeActionsClient(listOf(entry)), role = TenantRole.VIEWER)

        openMenuOf(entry)

        composeRule
            .onNodeWithText(resources.getString(R.string.plants_entry_analyse))
            .assertIsDisplayed()
        composeRule
            .onNodeWithText(resources.getString(R.string.plants_entry_edit))
            .assertDoesNotExist()
        composeRule
            .onNodeWithText(resources.getString(R.string.plants_entry_delete))
            .assertDoesNotExist()
    }

    /** A grower writes and rewrites, and does not delete. */
    @Test
    fun aGrowerIsOfferedEditButNotDelete() {
        val entry = diaryEntry("d1", "I repotted it.")
        showPage(listOf(entry), FakeActionsClient(listOf(entry)), role = TenantRole.GROWER)

        composeRule
            .onNode(composeAction)
            .assertIsDisplayed()

        openMenuOf(entry)

        // The menu is open — the edit item proves it — and the delete item is not in it.
        composeRule
            .onNodeWithText(resources.getString(R.string.plants_entry_edit))
            .assertIsDisplayed()
        composeRule
            .onNodeWithText(resources.getString(R.string.plants_entry_delete))
            .assertDoesNotExist()
    }

    @Test
    fun aLeadIsOfferedBothEditAndDelete() {
        val entry = diaryEntry("d1", "I repotted it.")
        showPage(listOf(entry), FakeActionsClient(listOf(entry)), role = TenantRole.LEAD)

        composeRule
            .onNode(composeAction)
            .assertIsDisplayed()

        openMenuOf(entry)

        composeRule
            .onNodeWithText(resources.getString(R.string.plants_entry_edit))
            .assertIsDisplayed()
        composeRule
            .onNodeWithText(resources.getString(R.string.plants_entry_delete))
            .assertIsDisplayed()
    }
}
