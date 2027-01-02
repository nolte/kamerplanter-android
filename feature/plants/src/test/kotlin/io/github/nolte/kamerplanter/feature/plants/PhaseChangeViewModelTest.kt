package io.github.nolte.kamerplanter.feature.plants

import androidx.lifecycle.SavedStateHandle
import io.github.nolte.kamerplanter.core.network.PhaseChangeOutcome
import io.github.nolte.kamerplanter.core.network.PhaseTarget
import io.github.nolte.kamerplanter.core.network.PhaseTargets
import io.github.nolte.kamerplanter.core.network.PlantDataChanges
import io.github.nolte.kamerplanter.core.network.PlantPhasesClient
import io.github.nolte.kamerplanter.core.network.SectionOutcome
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** What is asked of the instance, and what becomes of the dialogue for each answer. */
@OptIn(ExperimentalCoroutinesApi::class)
class PhaseChangeViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val client = FakeClient()
    private val changes = PlantDataChanges()
    private val saved = SavedStateHandle(mapOf(PlantDetailViewModel.PLANT_KEY_ARG to "p1"))
    private var announced = 0

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.openDialogue(): PhaseChangeViewModel {
        backgroundScope.launch(dispatcher) { changes.changes.collect { announced++ } }
        return PhaseChangeViewModel(
            phases = client,
            changes = changes,
            savedState = saved,
        ).apply {
            open()
            advanceUntilIdle()
        }
    }

    @Test
    fun `a change closes the dialogue and is announced`() = runTest(dispatcher) {
        val model = openDialogue()
        model.select(FLOWERING)
        model.writeReason("  done growing ")
        model.confirm()
        advanceUntilIdle()

        assertEquals(listOf("p1, e3, done growing, false"), client.asked)
        assertFalse(model.state.value.isOpen)
        assertTrue(model.state.value.isDone)
        assertEquals(1, announced)

        model.acknowledgeDone()
        assertFalse(model.state.value.isDone)
    }

    /** The words the web interface sends, so the history reads the same from either. */
    @Test
    fun `a change without a reason says how it was made`() = runTest(dispatcher) {
        val model = openDialogue()
        model.select(FLOWERING)
        model.confirm()
        model.open()
        model.select(FLOWERING)
        model.setCorrection(true)
        model.confirm()
        advanceUntilIdle()

        assertEquals(listOf("p1, e3, manual, false", "p1, e3, correction, true"), client.asked)
    }

    @Test
    fun `nothing is sent before a phase is chosen`() = runTest(dispatcher) {
        val model = openDialogue()
        model.confirm()
        advanceUntilIdle()

        assertTrue(client.asked.isEmpty())
    }

    @Test
    fun `a second press while the first is on its way sends nothing`() = runTest(dispatcher) {
        val model = openDialogue()
        val gate = CompletableDeferred<Unit>()
        client.gate = gate
        model.select(FLOWERING)
        model.confirm()
        model.confirm()
        model.dismiss()

        assertTrue("the answer needs somewhere to be read", model.state.value.isOpen)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, client.asked.size)
    }

    @Test
    fun `a refusal stays in the dialogue with the choice, until the choice changes`() = runTest(dispatcher) {
        val refusal = PhaseChangeOutcome.RunOwned("https://x/run")
        client.outcome = refusal
        val model = openDialogue()
        model.select(FLOWERING)
        model.confirm()
        advanceUntilIdle()

        assertTrue(model.state.value.isOpen)
        assertEquals(refusal, model.state.value.refusal)
        assertEquals(FLOWERING, model.state.value.selected)
        assertEquals(0, announced)

        model.select(HARVEST)
        assertNull(model.state.value.refusal)
    }

    /** What was chosen from is no longer the state, so the choice is asked for anew. */
    @Test
    fun `a conflict reads the phases again and tells the page`() = runTest(dispatcher) {
        client.outcome = PhaseChangeOutcome.Conflict("changed meanwhile")
        val model = openDialogue()
        model.select(FLOWERING)
        client.targets = SectionOutcome.Loaded(PhaseTargets(path = listOf(HARVEST)))
        model.confirm()
        advanceUntilIdle()

        val state = model.state.value
        assertEquals(listOf(HARVEST), state.targets.valueOrNull?.path)
        assertNull(state.selected)
        assertTrue(state.refusal is PhaseChangeOutcome.Conflict)
        assertEquals(1, announced)
    }

    /** It may have gone through: the page has to look, and the choice shows what is left of it. */
    @Test
    fun `a lost answer reads the state again and keeps what is still open`() = runTest(dispatcher) {
        client.outcome = PhaseChangeOutcome.Unanswered
        val model = openDialogue()
        model.select(FLOWERING)
        model.confirm()
        advanceUntilIdle()
        assertEquals("not made, so still on offer", FLOWERING, model.state.value.selected)
        assertEquals(1, announced)

        client.targets = SectionOutcome.Loaded(PhaseTargets(path = listOf(HARVEST)))
        model.confirm()
        advanceUntilIdle()
        assertNull("made, so no longer a choice", model.state.value.selected)
        assertEquals(PhaseChangeOutcome.Unanswered, model.state.value.refusal)
    }

    @Test
    fun `what was entered outlives the process`() = runTest(dispatcher) {
        openDialogue().apply {
            select(FLOWERING)
            writeReason("buds")
            setCorrection(true)
        }

        val restored = PhaseChangeViewModel(client, changes, saved).state.value

        assertTrue(restored.isOpen)
        assertEquals(FLOWERING, restored.selected)
        assertEquals("buds", restored.reason)
        assertTrue(restored.isCorrection)
    }

    @Test
    fun `a refused credential is said in the reader's language`() = runTest(dispatcher) {
        client.targets = SectionOutcome.Unauthorized

        assertEquals(R.string.plants_rejected_body, openDialogue().state.value.targetsFailure)
    }

    @Test
    fun `phases that could not be read can be asked for again`() = runTest(dispatcher) {
        client.targets = SectionOutcome.Unavailable("HTTP 500")
        val model = openDialogue()
        assertEquals(SectionState.Failed("HTTP 500"), model.state.value.targets)

        client.targets = SectionOutcome.Loaded(PhaseTargets(path = listOf(HARVEST)))
        model.loadTargets()
        advanceUntilIdle()
        assertEquals(listOf(HARVEST), model.state.value.targets.valueOrNull?.path)
    }

    @Test
    fun `opening again starts empty`() = runTest(dispatcher) {
        val model = openDialogue()
        model.select(FLOWERING)
        model.writeReason("x")
        model.setCorrection(true)
        model.dismiss()
        model.open()
        advanceUntilIdle()

        val state = model.state.value
        assertNull(state.selected)
        assertEquals("", state.reason)
        assertFalse(state.isCorrection)
    }
}

private val FLOWERING = PhaseTarget("e3", "flowering", "Flowering", "Blüte", typicalDays = 60)
private val HARVEST = PhaseTarget("e4", "harvest", "Harvest", "Ernte", typicalDays = 7)

private class FakeClient : PlantPhasesClient {

    var targets: SectionOutcome<PhaseTargets> =
        SectionOutcome.Loaded(PhaseTargets(path = listOf(FLOWERING, HARVEST)))
    var outcome: PhaseChangeOutcome = PhaseChangeOutcome.Done
    var gate: CompletableDeferred<Unit>? = null
    val asked = mutableListOf<String>()

    override suspend fun targets(plantKey: String): SectionOutcome<PhaseTargets> = targets

    override suspend fun change(
        plantKey: String,
        targetKey: String,
        reason: String,
        isCorrection: Boolean,
    ): PhaseChangeOutcome {
        asked += "$plantKey, $targetKey, $reason, $isCorrection"
        gate?.await()
        return outcome
    }
}
