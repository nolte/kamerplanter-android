package io.github.nolte.kamerplanter.feature.plants.calendar

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.lifecycle.SavedStateHandle
import io.github.nolte.kamerplanter.core.connection.Connection
import io.github.nolte.kamerplanter.core.connection.FakeConnectionStore
import io.github.nolte.kamerplanter.core.network.CalendarClient
import io.github.nolte.kamerplanter.core.network.CalendarEntry
import io.github.nolte.kamerplanter.core.network.CalendarOutcome
import io.github.nolte.kamerplanter.core.network.PlantDataChanges
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private var today = LocalDate.of(2026, 12, 30)
    private val client = FakeCalendar()
    private val changes = PlantDataChanges()
    private var filter = CalendarFilterStore(InMemoryPreferences())

    private fun viewModel(
        store: FakeConnectionStore = FakeConnectionStore(CONNECTED),
        place: SavedStateHandle = SavedStateHandle(),
    ) = CalendarViewModel(
        calendar = client,
        filter = filter,
        connections = store,
        changes = changes,
        clock = { Clock.fixed(today.atTime(12, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC) },
        place = place,
    )

    // --- where it stands --------------------------------------------------------------

    @Test
    fun `it opens on today`() = runTest(dispatcher) {
        val viewModel = viewModel()

        assertEquals(YearMonth.of(2026, 12), viewModel.state.value.month)
        assertEquals(today, viewModel.state.value.selected)
        assertEquals(listOf(YearMonth.of(2026, 12)), client.asked)
        assertEquals(setOf(LocalDate.of(2026, 12, 5)), viewModel.days().keys)
    }

    @Test
    fun `months are turned across the year, and the current one selects today again`() = runTest(dispatcher) {
        val viewModel = viewModel()

        repeat(2) { viewModel.nextMonth() }
        assertEquals(YearMonth.of(2027, 2), viewModel.state.value.month)
        assertEquals(LocalDate.of(2027, 2, 1), viewModel.state.value.selected)

        repeat(2) { viewModel.previousMonth() }
        assertEquals(today, viewModel.state.value.selected)
    }

    @Test
    fun `one step leads back to today, without asking again inside its month`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.select(LocalDate.of(2026, 12, 5))

        viewModel.showToday()
        assertEquals(today, viewModel.state.value.selected)
        assertEquals(1, client.asked.size)

        repeat(5) { viewModel.previousMonth() }
        viewModel.showToday()
        assertEquals(today, viewModel.state.value.selected)
        assertEquals(YearMonth.of(2026, 12), client.asked.last())
    }

    @Test
    fun `shown again it keeps the chosen day`() = runTest(dispatcher) {
        val place = SavedStateHandle()
        val viewModel = viewModel(place = place)
        viewModel.nextMonth()
        viewModel.select(LocalDate.of(2027, 1, 9))
        today = LocalDate.of(2026, 12, 31)

        viewModel.onShown()
        assertEquals(LocalDate.of(2027, 1, 9), viewModel.state.value.selected)
        assertEquals(today, viewModel.state.value.today)

        // The process ended in between.
        assertEquals(LocalDate.of(2027, 1, 9), viewModel(place = place).state.value.selected)
    }

    @Test
    fun `where no day was chosen it moves on with today, into another month too`() = runTest(dispatcher) {
        val viewModel = viewModel()
        today = LocalDate.of(2027, 1, 1)

        viewModel.onShown()

        assertEquals(today, viewModel.state.value.selected)
        assertEquals(YearMonth.of(2027, 1), viewModel.state.value.month)
        assertEquals(setOf(LocalDate.of(2027, 1, 5)), viewModel.days().keys)
    }

    @Test
    fun `refreshing after midnight moves on with today`() = runTest(dispatcher) {
        val viewModel = viewModel()
        today = LocalDate.of(2026, 12, 31)
        viewModel.refresh()
        assertEquals(today, viewModel.state.value.selected)
        assertEquals(today, viewModel.state.value.today)
        assertFalse(viewModel.state.value.isRefreshing)

        val answer = CompletableDeferred<CalendarOutcome>()
        client.answer = { answer.await() }
        today = LocalDate.of(2027, 1, 1)
        viewModel.refresh()
        assertEquals(YearMonth.of(2027, 1), viewModel.state.value.month)
        assertTrue(viewModel.state.value.isRefreshing)
        answer.complete(loaded(YearMonth.of(2027, 1)))
        assertEquals(setOf(LocalDate.of(2027, 1, 5)), viewModel.days().keys)
        assertFalse(viewModel.state.value.isRefreshing)
    }

    @Test
    fun `today is followed also where it was tapped`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.select(LocalDate.of(2026, 12, 5))
        viewModel.select(today)
        today = LocalDate.of(2026, 12, 31)

        viewModel.onShown()

        assertEquals(today, viewModel.state.value.selected)
    }

    // --- loading ----------------------------------------------------------------------

    @Test
    fun `an answer for a month already left is dropped`() = runTest(dispatcher) {
        val late = CompletableDeferred<CalendarOutcome>()
        client.answer = { if (it == YearMonth.of(2026, 12)) late.await() else loaded(it) }
        val viewModel = viewModel()
        assertEquals(CalendarContent.Loading, viewModel.state.value.content)

        viewModel.nextMonth()
        late.complete(loaded(YearMonth.of(2026, 12)))

        assertEquals(setOf(LocalDate.of(2027, 1, 5)), viewModel.days().keys)
    }

    @Test
    fun `turning the month shows nothing of the one before`() = runTest(dispatcher) {
        val viewModel = viewModel()
        client.answer = { CompletableDeferred<CalendarOutcome>().await() }

        viewModel.nextMonth()

        assertEquals(CalendarContent.Loading, viewModel.state.value.content)
    }

    @Test
    fun `it asks again each time it is shown and after care was changed`() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.onShown()
        changes.notifyChanged()

        assertEquals(3, client.asked.size)
    }

    @Test
    fun `shown while an answer is on its way it does not ask twice`() = runTest(dispatcher) {
        client.answer = { CompletableDeferred<CalendarOutcome>().await() }

        viewModel().onShown()

        assertEquals(1, client.asked.size)
    }

    @Test
    fun `refreshing keeps the month on the screen until the answer`() = runTest(dispatcher) {
        val viewModel = viewModel()
        val answer = CompletableDeferred<CalendarOutcome>()
        client.answer = { answer.await() }

        viewModel.refresh()
        assertTrue(viewModel.state.value.isRefreshing)
        assertEquals(1, viewModel.days().size)

        answer.complete(CalendarOutcome.Loaded(emptyList()))
        assertFalse(viewModel.state.value.isRefreshing)
        assertEquals(0, viewModel.days().size)
    }

    @Test
    fun `open details follow the instance and go with their month`() = runTest(dispatcher) {
        val viewModel = viewModel()
        fun entry() = (viewModel.days().values.single().single() as CalendarRow.Entry).entry
        viewModel.open(entry().copy(title = "As it was"))

        viewModel.onShown()
        assertEquals(entry(), viewModel.state.value.opened)

        client.answer = { CalendarOutcome.Unavailable("offline") }
        viewModel.onShown()
        assertNull(viewModel.state.value.opened)

        client.answer = ::loaded
        viewModel.retry()
        viewModel.open(entry())
        viewModel.nextMonth()
        assertNull(viewModel.state.value.opened)
    }

    @Test
    fun `open details never turn into those of another entry`() = runTest(dispatcher) {
        val viewModel = viewModel()
        val first = (viewModel.days().values.single().single() as CalendarRow.Entry).entry.copy(id = "")
        val second = first.copy(title = "Another")
        client.answer = { CalendarOutcome.Loaded(listOf(first, second)) }
        viewModel.open(second)

        viewModel.onShown()
        assertEquals(second, viewModel.state.value.opened)

        client.answer = { CalendarOutcome.Loaded(listOf(first)) }
        viewModel.onShown()
        assertNull(viewModel.state.value.opened)
    }

    // --- filter -----------------------------------------------------------------------

    @Test
    fun `a hidden category stays hidden in other months and keeps its chip there`() = runTest(dispatcher) {
        val viewModel = viewModel()
        assertEquals(listOf(CategoryChoice("custom", isVisible = true)), viewModel.choices())

        viewModel.toggle("custom")
        assertEquals(0, viewModel.days().size)
        assertEquals(1, client.asked.size)

        // A month without any task of its own.
        client.answer = { CalendarOutcome.Loaded(emptyList()) }
        viewModel.nextMonth()
        assertEquals(listOf(CategoryChoice("custom", isVisible = false)), viewModel.choices())

        client.answer = ::loaded
        viewModel.previousMonth()
        assertEquals(0, viewModel.days().size)
        viewModel.toggle("custom")
        assertEquals(1, viewModel.days().size)
    }

    @Test
    fun `the filter outlives the view and the instance`() = runTest(dispatcher) {
        viewModel().toggle("custom")

        val store = FakeConnectionStore(CONNECTED)
        val viewModel = viewModel(store)
        assertEquals(0, viewModel.days().size)

        store.save(CONNECTED.copy(baseUrl = "https://other.example"))
        assertEquals(0, viewModel.days().size)
    }

    @Test
    fun `a month waits for the filter rather than show what is hidden`() = runTest(dispatcher) {
        val stored = CompletableDeferred<Preferences>()
        filter = CalendarFilterStore(
            object : DataStore<Preferences> {
                override val data = flow { emit(stored.await()) }
                override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) = error("unused")
            },
        )
        val viewModel = viewModel()
        assertEquals(1, client.asked.size)
        assertEquals(CalendarContent.Loading, viewModel.state.value.content)

        stored.complete(preferencesOf(stringSetPreferencesKey("hidden_categories") to setOf("custom")))
        assertEquals(0, viewModel.days().size)
    }

    private fun CalendarViewModel.choices() = (state.value.content as CalendarContent.Days).categories

    // --- failures ---------------------------------------------------------------------

    @Test
    fun `a failure takes the earlier entries away, and trying again brings the month`() = runTest(dispatcher) {
        val viewModel = viewModel()
        client.answer = { CalendarOutcome.Unavailable("offline") }

        viewModel.onShown()
        assertEquals(CalendarContent.Failed(credentialRejected = false), viewModel.state.value.content)

        client.answer = ::loaded
        viewModel.retry()
        assertEquals(1, viewModel.days().size)
    }

    @Test
    fun `a refused credential is not asked with again until it was renewed`() = runTest(dispatcher) {
        val store = FakeConnectionStore(CONNECTED)
        client.answer = { CalendarOutcome.Unauthorized }
        val viewModel = viewModel(store)
        assertEquals(CalendarContent.Failed(credentialRejected = true), viewModel.state.value.content)

        viewModel.onShown()
        assertEquals(1, client.asked.size)

        client.answer = ::loaded
        store.save(CONNECTED.copy(keyHint = "…new"))
        assertEquals(1, viewModel.days().size)
    }

    @Test
    fun `without a connection nothing is asked, and connecting loads`() = runTest(dispatcher) {
        val store = FakeConnectionStore(null)
        val viewModel = viewModel(store)

        viewModel.onShown()
        viewModel.nextMonth()
        assertEquals(CalendarContent.NotConnected, viewModel.state.value.content)
        assertEquals(0, client.asked.size)

        store.save(CONNECTED)
        assertEquals(1, viewModel.days().size)
    }

    private fun CalendarViewModel.days() = (state.value.content as CalendarContent.Days).rows

    private class FakeCalendar : CalendarClient {
        val asked = mutableListOf<YearMonth>()
        var answer: suspend (YearMonth) -> CalendarOutcome = ::loaded

        override suspend fun loadMonth(month: YearMonth): CalendarOutcome {
            asked += month
            return answer(month)
        }
    }

    private companion object {
        val CONNECTED = Connection.ApiKey(baseUrl = "https://plants.example", tenantSlug = "demo", keyHint = "…k_x")

        /** One task on the fifth of the month. */
        fun loaded(month: YearMonth): CalendarOutcome = CalendarOutcome.Loaded(
            listOf(
                CalendarEntry(
                    id = "$month",
                    title = "Task of $month",
                    description = "",
                    category = "custom",
                    start = month.atDay(5).atStartOfDay().toInstant(ZoneOffset.UTC),
                    end = null,
                    isAllDay = true,
                    plantKey = null,
                    plantNames = emptyList(),
                ),
            ),
        )
    }
}
