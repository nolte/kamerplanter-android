package io.github.nolte.kamerplanter.feature.plants

import androidx.lifecycle.SavedStateHandle
import io.github.nolte.kamerplanter.core.network.PhaseChangeOutcome
import io.github.nolte.kamerplanter.core.network.PlantDataChanges
import io.github.nolte.kamerplanter.core.network.PlantPhase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.TimeZone

/** What is sent for a corrected or deleted entry, and what becomes of the dialogue. */
@OptIn(ExperimentalCoroutinesApi::class)
class PhaseHistoryViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val client = FakePhasesClient()
    private val changes = PlantDataChanges()
    private val zone = TimeZone.getDefault()
    private var announced = 0

    /** Five hours behind, so that an evening there is the next day on the instance. */
    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        TimeZone.setDefault(TimeZone.getTimeZone("America/Bogota"))
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(zone)
        Dispatchers.resetMain()
    }

    private fun TestScope.model(): PhaseHistoryViewModel {
        backgroundScope.launch(dispatcher) { changes.changes.collect { announced++ } }
        return PhaseHistoryViewModel(
            phases = client,
            changes = changes,
            savedStateHandle = SavedStateHandle(mapOf(PlantDetailViewModel.PLANT_KEY_ARG to "p1")),
        )
    }

    private val PhaseHistoryViewModel.editing get() = state.value.task as PhaseHistoryTask.Edit

    @Test
    fun `a start is moved in the reader's own days and sent alone`() = runTest(dispatcher) {
        val model = model()
        model.edit(PAST)
        val start = checkNotNull(model.editing.startedAt)
        assertEquals("the evening before, for this reader", 31, start.dayOfMonth)
        assertFalse("nothing was changed yet", model.state.value.canConfirm)

        model.moveStart(start.minusDays(1))
        model.confirm()
        advanceUntilIdle()

        assertEquals(listOf("dates h1, 2026-10-31T02:00:00Z, null"), client.asked)
        assertNull(model.state.value.task)
        assertEquals(R.string.plants_phase_dates_done, model.state.value.done)
        assertEquals(1, announced)
    }

    @Test
    fun `an end is sent alone as well, and the running phase has none`() = runTest(dispatcher) {
        val model = model()
        model.edit(PAST)
        model.moveEnd(checkNotNull(model.editing.endedAt).plusDays(1))
        model.confirm()
        model.edit(RUNNING)
        advanceUntilIdle()

        assertEquals(listOf("dates h1, null, 2026-11-21T12:00:00Z"), client.asked)
        assertNull(model.editing.endedAt)
    }

    @Test
    fun `moving a date back to where it was leaves nothing to send`() = runTest(dispatcher) {
        val model = model()
        model.edit(PAST)
        val start = checkNotNull(model.editing.startedAt)
        model.moveStart(start.minusDays(1))
        model.moveStart(start)

        assertFalse(model.state.value.canConfirm)
    }

    @Test
    fun `deleting is sent once however often it is pressed`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        client.gate = gate
        val model = model()
        model.delete(PhaseHistoryTask.Delete(RUNNING, isOnly = false))
        model.confirm()
        model.confirm()
        model.dismiss()
        assertNotNull("the answer needs somewhere to be read", model.state.value.task)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("delete h2"), client.asked)
        assertEquals(R.string.plants_phase_delete_done, model.state.value.done)
    }

    @Test
    fun `a refusal keeps the dates that were refused, until they change`() = runTest(dispatcher) {
        client.outcome = PhaseChangeOutcome.Failed("entered_at must be before exited_at")
        val model = model()
        model.edit(PAST)
        val late = checkNotNull(model.editing.startedAt).plusYears(1)
        model.moveStart(late)
        model.confirm()
        advanceUntilIdle()

        assertEquals(late, model.editing.startedAt)
        assertEquals(client.outcome, model.state.value.refusal)
        assertEquals(0, announced)

        model.moveStart(late.minusYears(2))
        assertNull(model.state.value.refusal)
        assertTrue(model.state.value.canConfirm)
    }

    /** What the dialogue shows is no longer the entry, so it is not offered for another try. */
    @Test
    fun `an entry changed elsewhere or left unanswered is read again and not sent again`() = runTest(dispatcher) {
        val model = model()
        listOf(PhaseChangeOutcome.Conflict("x"), PhaseChangeOutcome.Unanswered).forEach { outcome ->
            client.outcome = outcome
            model.delete(PhaseHistoryTask.Delete(PAST, isOnly = false))
            model.confirm()
            advanceUntilIdle()

            assertEquals(outcome, model.state.value.refusal)
            assertFalse(model.state.value.canConfirm)
        }
        assertEquals(2, announced)
    }
}

private val PAST = PlantPhase(
    name = "seedling",
    startedAt = "2026-11-01T02:00:00Z",
    endedAt = "2026-11-20T12:00:00Z",
    key = "h1",
)
private val RUNNING = PlantPhase(name = "vegetative", startedAt = "2026-11-20T12:00:00Z", key = "h2")
