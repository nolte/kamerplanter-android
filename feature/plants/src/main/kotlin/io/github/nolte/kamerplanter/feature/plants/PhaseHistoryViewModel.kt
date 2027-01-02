package io.github.nolte.kamerplanter.feature.plants

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nolte.kamerplanter.core.network.PhaseChangeOutcome
import io.github.nolte.kamerplanter.core.network.PlantDataChanges
import io.github.nolte.kamerplanter.core.network.PlantPhase
import io.github.nolte.kamerplanter.core.network.PlantPhasesClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import javax.inject.Inject

/** Puts the phase history right: the dates of an entry, or an entry that should not be there. */
@HiltViewModel
class PhaseHistoryViewModel @Inject constructor(
    private val phases: PlantPhasesClient,
    private val changes: PlantDataChanges,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val plantKey: String = checkNotNull(savedStateHandle[PlantDetailViewModel.PLANT_KEY_ARG]) {
        "a phase history needs the key of a plant"
    }

    private val _state = MutableStateFlow(PhaseHistoryState())
    val state: StateFlow<PhaseHistoryState> = _state.asStateFlow()

    fun edit(entry: PlantPhase) = begin(PhaseHistoryTask.Edit(entry))

    fun delete(task: PhaseHistoryTask.Delete) = begin(task)

    private fun begin(task: PhaseHistoryTask) {
        _state.value = PhaseHistoryState(task = task)
    }

    fun moveStart(to: ZonedDateTime) = editing { it.copy(startedAt = to) }

    fun moveEnd(to: ZonedDateTime) = editing { it.copy(endedAt = to) }

    private fun editing(block: (PhaseHistoryTask.Edit) -> PhaseHistoryTask.Edit) = _state.update {
        val task = it.task as? PhaseHistoryTask.Edit ?: return@update it
        it.copy(task = block(task), refusal = it.refusal.takeIf { _ -> it.isOutdated })
    }

    /** Ignored while a change is on its way: its answer needs somewhere to be read. */
    fun dismiss() = _state.update { if (it.isSaving) it else it.copy(task = null, refusal = null) }

    fun confirm() {
        val asked = _state.value
        val task = asked.task?.takeIf { asked.canConfirm } ?: return
        val entryKey = task.entry.key ?: return
        _state.update { it.copy(isSaving = true, refusal = null) }
        viewModelScope.launch {
            val outcome = when (task) {
                is PhaseHistoryTask.Edit -> phases.updateDates(
                    plantKey = plantKey,
                    entryKey = entryKey,
                    startedAt = task.newStart?.toInstant(),
                    endedAt = task.newEnd?.toInstant(),
                )
                is PhaseHistoryTask.Delete -> phases.deleteEntry(plantKey, entryKey)
            }
            _state.value = if (outcome == PhaseChangeOutcome.Done) {
                PhaseHistoryState(done = task.doneRes())
            } else {
                PhaseHistoryState(task = task, refusal = outcome)
            }
            if (outcome == PhaseChangeOutcome.Done || _state.value.isOutdated) changes.notifyChanged()
        }
    }

    private fun PhaseHistoryTask.doneRes(): Int = when (this) {
        is PhaseHistoryTask.Edit -> R.string.plants_phase_dates_done
        is PhaseHistoryTask.Delete -> R.string.plants_phase_delete_done
    }

    /** It has been announced; announcing it again would be news of nothing. */
    fun acknowledgeDone() = _state.update { it.copy(done = null) }
}
