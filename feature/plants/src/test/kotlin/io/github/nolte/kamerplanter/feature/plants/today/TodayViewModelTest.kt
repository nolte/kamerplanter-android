package io.github.nolte.kamerplanter.feature.plants.today

import io.github.nolte.kamerplanter.core.connection.Connection
import io.github.nolte.kamerplanter.core.connection.ConnectionStore
import io.github.nolte.kamerplanter.core.connection.FakeConnectionStore
import io.github.nolte.kamerplanter.core.network.CareAction
import io.github.nolte.kamerplanter.core.network.CareOverviewClient
import io.github.nolte.kamerplanter.core.network.CareOverviewOutcome
import io.github.nolte.kamerplanter.core.network.DueCare
import io.github.nolte.kamerplanter.core.network.PlantDataChanges
import io.github.nolte.kamerplanter.core.notifications.CareInView
import io.github.nolte.kamerplanter.core.notifications.FakePublisher
import io.github.nolte.kamerplanter.core.notifications.FakeSchedule
import io.github.nolte.kamerplanter.core.notifications.InMemoryRecordStore
import io.github.nolte.kamerplanter.core.notifications.NotificationControl
import io.github.nolte.kamerplanter.core.notifications.NotificationRecords
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        client: CareOverviewClient = StubCareClient(CareOverviewOutcome.Loaded(listOf(LATE))),
        store: ConnectionStore = FakeConnectionStore(CONNECTED),
        changes: PlantDataChanges = PlantDataChanges(),
    ) = TodayViewModel(
        care = client,
        connections = store,
        changes = changes,
        notifications = notifications,
        careInView = careInView,
    )

    private val records = InMemoryRecordStore()
    private val careInView = CareInView()
    private val notifications =
        NotificationControl(
            NotificationRecords(records),
            FakeConnectionStore(),
            FakeSchedule(),
            FakePublisher(),
        )

    // --- notifications ----------------------------------------------------------------

    @Test
    fun `the hint stays until it is dismissed`() = runTest(dispatcher) {
        val viewModel = viewModel()
        assertTrue(viewModel.isHintDue.value)

        viewModel.dismissHint()
        notifications.onDisconnecting()

        assertFalse(viewModel.isHintDue.value)
        assertFalse(viewModel().isHintDue.value)
    }

    @Test
    fun `the hint does not return once notifications were on, not even after switching off`() = runTest(dispatcher) {
        notifications.switch(on = true)
        notifications.switch(on = false)
        notifications.onDisconnecting()

        assertFalse(viewModel().isHintDue.value)
    }

    /** Switched on by a build that did not know the hint yet. */
    @Test
    fun `the hint never tells a user of notifications about them`() = runTest(dispatcher) {
        records.updateData { it.copy(isOn = true) }
        assertFalse(viewModel().isHintDue.value)

        notifications.switch(on = false)
        assertFalse(viewModel().isHintDue.value)
    }

    @Test
    fun `care a check found loads the list again`() = runTest(dispatcher) {
        val client = StubCareClient(CareOverviewOutcome.Loaded(listOf(LATE)))
        viewModel(client)
        val before = client.loads

        careInView.refresh()

        assertEquals(before + 1, client.loads)
    }

    @Test
    fun `a check can tell whether the view is on the screen`() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.onShown()
        assertTrue(careInView.isShown)

        viewModel.onHidden()
        assertFalse(careInView.isShown)
    }

    // --- grouping -------------------------------------------------------------------

    /**
     * The instance's order within a group, and the instance's word for which group. The input
     * is interleaved, and the dates are chosen so that sorting by date would give a different
     * answer in every group.
     */
    @Test
    fun `groups by the instance's urgency and keeps its order inside each group`() = runTest(dispatcher) {
        val reminders = listOf(
            due("p1", "watering", "upcoming", "2026-09-09"),
            due("p2", "watering", "overdue", "2026-08-15"),
            due("p3", "watering", "due_today", "2026-08-20"),
            due("p4", "watering", "overdue", "2026-08-01"),
            due("p5", "watering", "upcoming", "2026-09-01"),
        )
        val viewModel = viewModel(StubCareClient(CareOverviewOutcome.Loaded(reminders)))
        advanceUntilIdle()

        val sections = (viewModel.state.value as TodayState.Content).sections
        assertEquals(listOf(Urgency.OVERDUE, Urgency.DUE_TODAY, Urgency.UPCOMING), sections.map { it.urgency })
        assertEquals(
            listOf(listOf("p2", "p4"), listOf("p3"), listOf("p1", "p5")),
            sections.map { section -> section.reminders.map { it.plantKey } },
        )
    }

    /** A date in the past does not make a reminder overdue; the instance saying so does. */
    @Test
    fun `does not derive urgency from the date`() = runTest(dispatcher) {
        val viewModel = viewModel(
            StubCareClient(CareOverviewOutcome.Loaded(listOf(due("p1", "watering", "upcoming", "1999-01-01")))),
        )
        advanceUntilIdle()

        val sections = (viewModel.state.value as TodayState.Content).sections
        assertEquals(listOf(Urgency.UPCOMING), sections.map { it.urgency })
    }

    @Test
    fun `an urgency it has never heard of lands in the last group and is not dropped`() = runTest(dispatcher) {
        val odd = due("p1", "leaf_polishing", "someday", null)
        val viewModel = viewModel(StubCareClient(CareOverviewOutcome.Loaded(listOf(odd, LATE))))
        advanceUntilIdle()

        val sections = (viewModel.state.value as TodayState.Content).sections
        assertEquals(TodaySection(Urgency.UPCOMING, listOf(odd)), sections.last())
        assertEquals(2, sections.sumOf { it.reminders.size })
    }

    @Test
    fun `a group with nothing in it is not listed`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        val sections = (viewModel.state.value as TodayState.Content).sections
        assertEquals(listOf(Urgency.OVERDUE), sections.map { it.urgency })
    }

    // --- the states a user has to tell apart ----------------------------------------

    @Test
    fun `nothing due reads differently from a failure`() = runTest(dispatcher) {
        val viewModel = viewModel(StubCareClient(CareOverviewOutcome.Loaded(emptyList())))
        advanceUntilIdle()

        assertEquals(TodayState.NothingDue(), viewModel.state.value)
    }

    @Test
    fun `shows the not-connected state and fetches nothing while disconnected`() = runTest(dispatcher) {
        val client = StubCareClient(CareOverviewOutcome.Loaded(listOf(LATE)))
        val viewModel = viewModel(client = client, store = FakeConnectionStore(null))
        advanceUntilIdle()
        viewModel.onShown()
        viewModel.refresh()
        viewModel.retry()
        advanceUntilIdle()

        assertEquals(TodayState.NotConnected, viewModel.state.value)
        assertEquals(0, client.loads)
    }

    @Test
    fun `drops the reminders when the instance disconnects`() = runTest(dispatcher) {
        val store = FakeConnectionStore(CONNECTED)
        val viewModel = viewModel(store = store)
        advanceUntilIdle()

        store.set(null)
        advanceUntilIdle()

        assertEquals(TodayState.NotConnected, viewModel.state.value)
    }

    @Test
    fun `an unreachable instance offers a retry, and the retry can succeed`() = runTest(dispatcher) {
        val client = StubCareClient(CareOverviewOutcome.Unavailable("boom"))
        val viewModel = viewModel(client)
        advanceUntilIdle()
        assertEquals(TodayState.Failed(credentialRejected = false), viewModel.state.value)

        client.outcome = CareOverviewOutcome.Loaded(listOf(LATE))
        viewModel.retry()
        advanceUntilIdle()

        assertEquals(TodayState.Content(listOf(TodaySection(Urgency.OVERDUE, listOf(LATE)))), viewModel.state.value)
    }

    /** The one failure asking again cannot fix: no reload, however the tab is poked. */
    @Test
    fun `a rejected credential is not asked about again until the connection changes`() = runTest(dispatcher) {
        val store = FakeConnectionStore(CONNECTED)
        val client = StubCareClient(CareOverviewOutcome.Unauthorized)
        val changes = PlantDataChanges()
        val viewModel = viewModel(client, store, changes)
        advanceUntilIdle()
        assertEquals(TodayState.Failed(credentialRejected = true), viewModel.state.value)

        viewModel.onShown()
        viewModel.refresh()
        changes.notifyChanged()
        advanceUntilIdle()
        assertEquals(1, client.loads)

        // Re-pairing with the same instance yields an identical address; it must still load.
        client.outcome = CareOverviewOutcome.Loaded(listOf(LATE))
        store.set(CONNECTED.copy(keyHint = "…new"))
        advanceUntilIdle()

        assertEquals(2, client.loads)
        assertEquals(TodayState.Content(listOf(TodaySection(Urgency.OVERDUE, listOf(LATE)))), viewModel.state.value)
    }

    // --- reloading ------------------------------------------------------------------

    @Test
    fun `reloads every time it is shown`() = runTest(dispatcher) {
        val client = StubCareClient(CareOverviewOutcome.Loaded(listOf(LATE)))
        val viewModel = viewModel(client)
        advanceUntilIdle()

        viewModel.onShown()
        advanceUntilIdle()
        viewModel.onShown()
        advanceUntilIdle()

        assertEquals(3, client.loads)
    }

    @Test
    fun `reloads on pull-to-refresh and when a change is announced elsewhere`() = runTest(dispatcher) {
        val changes = PlantDataChanges()
        val client = StubCareClient(CareOverviewOutcome.Loaded(listOf(LATE)))
        val viewModel = viewModel(client, changes = changes)
        advanceUntilIdle()

        viewModel.refresh()
        advanceUntilIdle()
        changes.notifyChanged()
        advanceUntilIdle()

        assertEquals(3, client.loads)
    }

    /** Being shown arrives together with the first load; that is one question, not two. */
    @Test
    fun `does not ask twice while an answer is on its way`() = runTest(dispatcher) {
        val client = GatedCareClient()
        val viewModel = viewModel(client)
        advanceUntilIdle()

        viewModel.onShown()
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(1, client.gates.size)
        assertEquals(TodayState.Loading, viewModel.state.value)
    }

    @Test
    fun `keeps the list up while it refreshes, and marks it`() = runTest(dispatcher) {
        val client = GatedCareClient()
        val viewModel = viewModel(client)
        advanceUntilIdle()
        client.gates[0].complete(CareOverviewOutcome.Loaded(listOf(LATE)))
        advanceUntilIdle()
        val shown = TodayState.Content(listOf(TodaySection(Urgency.OVERDUE, listOf(LATE))))
        assertEquals(shown, viewModel.state.value)

        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(shown.copy(refreshing = true), viewModel.state.value)

        client.gates[1].complete(CareOverviewOutcome.Loaded(emptyList()))
        advanceUntilIdle()
        assertEquals(TodayState.NothingDue(), viewModel.state.value)
    }

    /** Being shown again reloads, but does not put an indicator over the list. */
    @Test
    fun `a reload on being shown keeps the list up without marking it`() = runTest(dispatcher) {
        val client = GatedCareClient()
        val viewModel = viewModel(client)
        advanceUntilIdle()
        client.gates[0].complete(CareOverviewOutcome.Loaded(listOf(LATE)))
        advanceUntilIdle()

        viewModel.onShown()
        advanceUntilIdle()

        assertEquals(2, client.gates.size)
        assertEquals(TodayState.Content(listOf(TodaySection(Urgency.OVERDUE, listOf(LATE)))), viewModel.state.value)
    }

    /**
     * The answer in flight may have been read before the write that was just announced, so
     * it must not be what ends up on screen.
     */
    @Test
    fun `a change announced while an answer is on its way supersedes that answer`() = runTest(dispatcher) {
        val changes = PlantDataChanges()
        val client = GatedCareClient()
        val viewModel = viewModel(client, changes = changes)
        advanceUntilIdle()

        changes.notifyChanged()
        advanceUntilIdle()
        assertEquals(2, client.gates.size)
        client.gates[0].complete(CareOverviewOutcome.Loaded(listOf(LATE)))
        client.gates[1].complete(CareOverviewOutcome.Loaded(emptyList()))
        advanceUntilIdle()

        assertEquals(TodayState.NothingDue(), viewModel.state.value)
    }

    /** A failure page must not sit there offering a retry for a request already running. */
    @Test
    fun `being shown again after a failure goes back to loading`() = runTest(dispatcher) {
        val client = GatedCareClient()
        val viewModel = viewModel(client)
        advanceUntilIdle()
        client.gates[0].complete(CareOverviewOutcome.Unavailable("boom"))
        advanceUntilIdle()

        viewModel.onShown()
        advanceUntilIdle()

        assertEquals(TodayState.Loading, viewModel.state.value)
    }

    /**
     * Coming back to the tab reloads silently; pulling right then must still be answered
     * visibly, by the load already running rather than by a second one.
     */
    @Test
    fun `a pull during a silent reload marks the list and asks only once`() = runTest(dispatcher) {
        val client = GatedCareClient()
        val viewModel = viewModel(client)
        advanceUntilIdle()
        client.gates[0].complete(CareOverviewOutcome.Loaded(listOf(LATE)))
        advanceUntilIdle()
        val shown = TodayState.Content(listOf(TodaySection(Urgency.OVERDUE, listOf(LATE))))

        viewModel.onShown()
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(2, client.gates.size)
        assertEquals(shown.copy(refreshing = true), viewModel.state.value)

        client.gates[1].complete(CareOverviewOutcome.Loaded(listOf(LATE)))
        advanceUntilIdle()
        assertEquals(shown, viewModel.state.value)
    }

    /** A list that could not be refreshed is no longer known to be current, and is not shown as if it were. */
    @Test
    fun `a failed refresh replaces the list with the failure`() = runTest(dispatcher) {
        val client = StubCareClient(CareOverviewOutcome.Loaded(listOf(LATE)))
        val viewModel = viewModel(client)
        advanceUntilIdle()

        client.outcome = CareOverviewOutcome.Unavailable("boom")
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(TodayState.Failed(credentialRejected = false), viewModel.state.value)
    }

    /** A slow answer from the old instance must not land on the new one's screen. */
    @Test
    fun `switching instance discards the load against the old one`() = runTest(dispatcher) {
        val store = FakeConnectionStore(CONNECTED)
        val client = GatedCareClient()
        val viewModel = viewModel(client, store)
        advanceUntilIdle()

        store.set(CONNECTED.copy(tenantSlug = "other"))
        advanceUntilIdle()
        client.gates[1].complete(CareOverviewOutcome.Loaded(emptyList()))
        client.gates[0].complete(CareOverviewOutcome.Loaded(listOf(LATE)))
        advanceUntilIdle()

        assertEquals(TodayState.NothingDue(), viewModel.state.value)
    }
}

// --- doubles -------------------------------------------------------------------------

private val CONNECTED = Connection.ApiKey(
    baseUrl = "https://plants.example",
    tenantSlug = "demo",
    keyHint = "…k_x",
)

private fun due(plantKey: String, kind: String, urgency: String, dueDate: String?) = DueCare(
    plantKey = plantKey,
    plantName = "Plant $plantKey",
    species = null,
    action = CareAction(kind = kind, urgency = urgency, dueDate = dueDate),
)

private val LATE = due("late", "watering", "overdue", "2026-08-11")

private class StubCareClient(var outcome: CareOverviewOutcome) : CareOverviewClient {
    var loads: Int = 0
        private set

    override suspend fun loadDueCare(): CareOverviewOutcome {
        loads++
        return outcome
    }
}

/** Gives every call its own gate, so a cancelled load can be told from a live one. */
private class GatedCareClient : CareOverviewClient {
    val gates = mutableListOf<CompletableDeferred<CareOverviewOutcome>>()

    override suspend fun loadDueCare(): CareOverviewOutcome =
        CompletableDeferred<CareOverviewOutcome>().also { gates += it }.await()
}
