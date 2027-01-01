package io.github.nolte.kamerplanter.feature.plants.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nolte.kamerplanter.core.connection.Connection
import io.github.nolte.kamerplanter.core.connection.ConnectionStore
import io.github.nolte.kamerplanter.core.network.CalendarClient
import io.github.nolte.kamerplanter.core.network.CalendarEntry
import io.github.nolte.kamerplanter.core.network.CalendarOutcome
import io.github.nolte.kamerplanter.core.network.PlantDataChanges
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Provider

/**
 * One month of the instance's calendar at a time.
 *
 * Nothing is kept of a month once it is left: shown again, it is asked for again (R18).
 */
@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val calendar: CalendarClient,
    private val filter: CalendarFilterStore,
    connections: ConnectionStore,
    changes: PlantDataChanges,
    /** Asked anew each time: a clock holds its time zone, and the phone may travel. */
    private val clock: Provider<Clock>,
    private val place: SavedStateHandle,
) : ViewModel() {

    private val _state = MutableStateFlow(placed(CalendarContent.Loading))
    val state: StateFlow<CalendarState> = _state.asStateFlow()

    /** The load in flight; a month that is left takes its load with it. */
    private var loading: Job? = null

    private var connected = false

    /** What the month on the screen was made of, hidden entries included. */
    private var entries: List<CalendarEntry> = emptyList()

    init {
        viewModelScope.launch {
            connections.connection
                // The same keying as "Today": another instance, or a way out of a refused credential.
                .distinctUntilChanged { old, new -> old.addresses() == new.addresses() && !credentialWasRejected() }
                .collect { connection ->
                    loading?.cancel()
                    connected = connection != null
                    startOver()
                }
        }
        viewModelScope.launch {
            filter.hidden.collect { hidden ->
                _state.update {
                    if (it.content is CalendarContent.Days) it.copy(content = days(it.month, hidden)) else it
                }
            }
        }
        // Care was confirmed somewhere: an answer already on its way may be older than that.
        viewModelScope.launch { changes.changes.collect { if (catchUp()) reload() } }
    }

    /** The view came on the screen; the calendar may have changed since. */
    fun onShown() {
        if (catchUp() && loading?.isActive != true) reload()
    }

    fun select(day: LocalDate) {
        // Today is followed rather than chosen, or tomorrow would open on yesterday.
        if (day == today()) place.remove<String>(DAY) else place[DAY] = day.toString()
        _state.update { it.copy(selected = day) }
    }

    fun open(entry: CalendarEntry) = _state.update { it.copy(opened = entry) }

    fun close() = _state.update { it.copy(opened = null) }

    /** Hides a category or brings it back. */
    fun toggle(category: String) {
        viewModelScope.launch { filter.toggle(category) }
    }

    fun previousMonth() = show(_state.value.month.minusMonths(1))

    fun nextMonth() = show(_state.value.month.plusMonths(1))

    /** Back to today, and from there on along with it. */
    fun showToday() {
        place.remove<String>(DAY)
        catchUp()
    }

    /** Pull-to-refresh. */
    fun refresh() {
        catchUp()
        // Also where that turned the month: the indicator waits for the answer to let go.
        _state.update { it.copy(isRefreshing = true) }
        load()
    }

    /** The retry a failed load offers. */
    fun retry() = startOver()

    private fun show(month: YearMonth) {
        if (month == YearMonth.from(today())) place.remove<String>(DAY) else place[DAY] = month.atDay(1).toString()
        startOver()
    }

    /**
     * Brings the state to the chosen place as of now: the day may have changed meanwhile.
     *
     * `false` where that is another month, which is then being loaded already.
     */
    private fun catchUp(): Boolean {
        val now = with(_state.value) { placed(content).copy(isRefreshing = isRefreshing, opened = opened) }
        val isSameMonth = now.month == _state.value.month
        if (isSameMonth) _state.value = now else startOver()
        return isSameMonth
    }

    /** From the spinner: there is nothing on the screen that belongs to the month now shown. */
    private fun startOver() {
        _state.value = placed(if (connected) CalendarContent.Loading else CalendarContent.NotConnected)
        if (connected) load()
    }

    /** Asks again, keeping what is on the screen meanwhile. */
    private fun reload() {
        if (!connected || credentialWasRejected()) return
        if (_state.value.content is CalendarContent.Failed) startOver() else load()
    }

    private fun load() {
        loading?.cancel()
        val month = _state.value.month
        loading = viewModelScope.launch {
            val outcome = calendar.loadMonth(month)
            val content = when (outcome) {
                is CalendarOutcome.Loaded -> {
                    val hidden = filter.hidden.first()
                    entries = outcome.entries
                    days(month, hidden)
                }
                CalendarOutcome.Unauthorized -> CalendarContent.Failed(credentialRejected = true)
                // Also in place of a month that was on the screen: it can no longer be called current.
                is CalendarOutcome.Unavailable -> CalendarContent.Failed(credentialRejected = false)
            }
            // Details are entries too: as the instance has them now, or not at all (R18).
            val current = (outcome as? CalendarOutcome.Loaded)?.entries.orEmpty()
            _state.update { state ->
                val opened = state.opened?.let(current::nowOf)
                state.copy(content = content, isRefreshing = false, opened = opened)
            }
        }
    }

    /** The chosen place, which is today for as long as the user has chosen none. */
    private fun placed(content: CalendarContent): CalendarState {
        val today = today()
        val selected = place.get<String>(DAY)?.let(LocalDate::parse) ?: today
        return CalendarState(YearMonth.from(selected), selected, today, content)
    }

    private fun days(month: YearMonth, hidden: Set<String>) =
        entries.asDays(month, today(), clock.get().zone, hidden)

    private fun today(): LocalDate = LocalDate.now(clock.get())

    private fun credentialWasRejected(): Boolean =
        (_state.value.content as? CalendarContent.Failed)?.credentialRejected == true

    private companion object {

        /** The day the user chose, which names the month too. */
        const val DAY = "day"
    }
}

/**
 * What became of [old], or `null` where that cannot be told.
 *
 * The instance does not promise that ids are there or unique, and the details of another entry
 * would be worse than none.
 */
private fun List<CalendarEntry>.nowOf(old: CalendarEntry): CalendarEntry? =
    find { it == old } ?: filter { it.id == old.id && it.id.isNotBlank() }.singleOrNull()

/** What identifies the instance-and-tenant the calendar belongs to. */
private fun Connection?.addresses(): String? = this?.let { "${it.baseUrl}/${it.tenantSlug}" }
