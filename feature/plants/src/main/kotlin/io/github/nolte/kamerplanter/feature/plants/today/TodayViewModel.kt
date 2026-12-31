package io.github.nolte.kamerplanter.feature.plants.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nolte.kamerplanter.core.connection.Connection
import io.github.nolte.kamerplanter.core.connection.ConnectionStore
import io.github.nolte.kamerplanter.core.network.CareOverviewClient
import io.github.nolte.kamerplanter.core.network.CareOverviewOutcome
import io.github.nolte.kamerplanter.core.network.PlantDataChanges
import io.github.nolte.kamerplanter.core.notifications.CareInView
import io.github.nolte.kamerplanter.core.notifications.NotificationControl
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Drives the Today tab.
 *
 * Follows the connection the way the plant list does — connecting loads, disconnecting clears
 * — and differs from it in one deliberate way: this view reloads every time it is shown. The
 * plant list avoids that because it costs a request per plant; this is a single call, and a
 * list of what is due *now* that still shows what was due an hour ago is answering yesterday's
 * question.
 */
@HiltViewModel
class TodayViewModel @Inject constructor(
    private val care: CareOverviewClient,
    connections: ConnectionStore,
    changes: PlantDataChanges,
    private val notifications: NotificationControl,
    private val careInView: CareInView,
) : ViewModel() {

    /** Points out that notifications exist, until dismissed or switched on once (R5). */
    val isHintDue: StateFlow<Boolean> =
        notifications.isHintDue.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _state = MutableStateFlow<TodayState>(TodayState.Loading)
    val state: StateFlow<TodayState> = _state.asStateFlow()

    /** The load in flight; held so a change of instance can cancel a load against the old one. */
    private var loading: Job? = null

    /** Whether there is an instance to ask. Set by the connection, read by every reload. */
    private var connected = false

    init {
        viewModelScope.launch {
            connections.connection
                // Only a change of instance matters, and a stuck refused credential: the same
                // keying, for the same reasons, as the plant list.
                .distinctUntilChanged { old, new ->
                    old.addresses() == new.addresses() && !credentialWasRejected()
                }
                .collect { connection ->
                    loading?.cancel()
                    connected = connection != null
                    if (connected) {
                        // Another tenant's reminders must not stay up while the new one loads.
                        _state.value = TodayState.Loading
                        load()
                    } else {
                        _state.value = TodayState.NotConnected
                    }
                }
        }
        // A plant's page confirmed something, or a check found new care: what is due has changed. An answer already on
        // its way may have been read before that write, so it is discarded rather than
        // trusted — skipping the reload here would leave the confirmed reminder on screen.
        viewModelScope.launch {
            merge(changes.changes, careInView.refreshes).collect { reload(supersede = true, visibly = false) }
        }
    }

    /** The tab came into view. Called on every resume, not only the first. */
    fun onShown() {
        careInView.isShown = true
        reload(supersede = false, visibly = false)
    }

    /** The tab is out of view: from here on due care is announced as a notification again. */
    fun onHidden() {
        careInView.isShown = false
    }

    fun dismissHint() {
        viewModelScope.launch { notifications.dismissHint() }
    }

    /** Pull-to-refresh. */
    fun refresh() = reload(supersede = false, visibly = true)

    /** The retry a failed load offers. Starts over from the spinner: there is no list to keep. */
    fun retry() {
        if (!connected) return
        loading?.cancel()
        _state.value = TodayState.Loading
        load()
    }

    /**
     * Asks again, keeping what is on screen while the answer is on its way.
     *
     * Does nothing while disconnected or after a refused credential, where asking again
     * cannot help. Unless told to [supersede], it also does nothing while a load is already
     * running: showing the tab and its first load arrive together, and two requests for one
     * answer would be waste.
     *
     * Only a reload the user asked for is shown [visibly]. The one on every resume would
     * otherwise flash an indicator over a list that, nearly always, comes back unchanged.
     */
    private fun reload(supersede: Boolean, visibly: Boolean) {
        if (!connected || credentialWasRejected()) return
        // Marked before anything else can return: a pull that meets a load already running
        // still has to show that something is happening, and that load clears the mark.
        if (visibly) {
            when (val shown = _state.value) {
                is TodayState.Content -> _state.value = shown.copy(refreshing = true)
                is TodayState.NothingDue -> _state.value = shown.copy(refreshing = true)
                else -> Unit
            }
        }
        if (loading?.isActive == true) {
            if (!supersede) return
            loading?.cancel()
        }
        // A failure page with a request quietly running behind it would offer a retry for
        // something already being retried.
        if (_state.value is TodayState.Failed) _state.value = TodayState.Loading
        load()
    }

    private fun load() {
        loading = viewModelScope.launch {
            _state.value = when (val outcome = care.loadDueCare()) {
                is CareOverviewOutcome.Loaded ->
                    if (outcome.reminders.isEmpty()) {
                        TodayState.NothingDue()
                    } else {
                        TodayState.Content(outcome.reminders.intoSections())
                    }
                CareOverviewOutcome.Unauthorized -> TodayState.Failed(credentialRejected = true)
                // Also when a list was on screen: a failed reload leaves nothing that can
                // honestly be called current, and an old list shown as today's would be
                // exactly the stale answer this view exists to avoid.
                is CareOverviewOutcome.Unavailable -> TodayState.Failed(credentialRejected = false)
            }
        }
    }

    private fun credentialWasRejected(): Boolean =
        (_state.value as? TodayState.Failed)?.credentialRejected == true
}

/** What identifies the instance-and-tenant the reminders belong to. */
private fun Connection?.addresses(): String? = this?.let { "${it.baseUrl}/${it.tenantSlug}" }
