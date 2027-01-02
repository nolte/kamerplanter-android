package io.github.nolte.kamerplanter.feature.plants

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nolte.kamerplanter.core.network.PhaseChangeOutcome
import io.github.nolte.kamerplanter.core.network.PhaseTarget
import io.github.nolte.kamerplanter.core.network.PlantDataChanges
import io.github.nolte.kamerplanter.core.network.PlantPhasesClient
import io.github.nolte.kamerplanter.core.network.SectionOutcome
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Changes one plant's phase.
 *
 * Apart from the page's own ViewModel because it shares nothing with it but the plant: the
 * page learns of a change the way the list and the calendar do, through [PlantDataChanges].
 */
@HiltViewModel
class PhaseChangeViewModel @Inject constructor(
    private val phases: PlantPhasesClient,
    private val changes: PlantDataChanges,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val plantKey: String = checkNotNull(savedState[PlantDetailViewModel.PLANT_KEY_ARG]) {
        "a phase change needs the key of a plant"
    }

    private val _state = MutableStateFlow(
        PhaseChangeState(
            isOpen = savedState[OPEN] ?: false,
            selectedKey = savedState[SELECTED],
            reason = savedState[REASON] ?: "",
            isCorrection = savedState[CORRECTION] ?: false,
        ),
    )
    val state: StateFlow<PhaseChangeState> = _state.asStateFlow()

    private var loading: Job? = null

    init {
        if (_state.value.isOpen) loadTargets()
    }

    /** Opens the dialogue empty, whatever was left in it last time. */
    fun open() {
        change { PhaseChangeState(isOpen = true) }
        loadTargets()
    }

    /** Ignored while a change is on its way: its answer needs somewhere to be read. */
    fun dismiss() {
        if (_state.value.isSaving) return
        loading?.cancel()
        change { it.copy(isOpen = false) }
    }

    fun loadTargets() {
        loading?.cancel()
        loading = viewModelScope.launch {
            change { it.copy(targets = SectionState.Loading, targetsFailure = null) }
            when (val outcome = phases.targets(plantKey)) {
                is SectionOutcome.Loaded -> change { it.copy(targets = SectionState.Loaded(outcome.value)) }
                is SectionOutcome.Unavailable -> targetsFailed(outcome.reason)
                SectionOutcome.NotFound -> targetsFailed("", R.string.plants_detail_gone)
                SectionOutcome.Unauthorized -> targetsFailed("", R.string.plants_rejected_body)
            }
        }
    }

    private fun targetsFailed(reason: String, @StringRes wording: Int? = null) =
        change { it.copy(targets = SectionState.Failed(reason), targetsFailure = wording) }

    fun select(target: PhaseTarget) = change { it.copy(selectedKey = target.key, refusal = null) }

    fun writeReason(reason: String) = change { it.copy(reason = reason) }

    fun setCorrection(isCorrection: Boolean) =
        change { it.copy(isCorrection = isCorrection, refusal = null) }

    /** What somebody has entered outlives the process, like a diary entry being written. */
    private fun change(block: (PhaseChangeState) -> PhaseChangeState) {
        _state.update(block)
        with(_state.value) {
            savedState[OPEN] = isOpen
            savedState[SELECTED] = selectedKey
            savedState[REASON] = reason
            savedState[CORRECTION] = isCorrection
        }
    }

    fun confirm() {
        val asked = _state.value
        val target = asked.selected?.takeIf { asked.canConfirm } ?: return
        change { it.copy(isSaving = true, refusal = null) }
        viewModelScope.launch {
            val outcome = phases.change(
                plantKey = plantKey,
                targetKey = target.key,
                reason = asked.reason.trim().ifEmpty {
                    if (asked.isCorrection) REASON_CORRECTION else REASON_MANUAL
                },
                isCorrection = asked.isCorrection,
            )
            if (outcome == PhaseChangeOutcome.Done) {
                change { PhaseChangeState(isDone = true) }
                changes.notifyChanged()
                return@launch
            }
            val isConflict = outcome is PhaseChangeOutcome.Conflict
            change {
                it.copy(
                    isSaving = false,
                    refusal = outcome,
                    selectedKey = it.selectedKey.takeUnless { isConflict },
                )
            }
            if (isConflict || outcome == PhaseChangeOutcome.Unanswered) {
                // What the reader chose from is, or may be, no longer the state: show the one
                // that is. A phase the plant did reach drops out of the choice by itself.
                changes.notifyChanged()
                loadTargets()
            }
        }
    }

    /** The change has been announced; announcing it again would be news of nothing. */
    fun acknowledgeDone() = change { it.copy(isDone = false) }

    private companion object {
        const val OPEN = "phaseChange.isOpen"
        const val SELECTED = "phaseChange.selectedKey"
        const val REASON = "phaseChange.reason"
        const val CORRECTION = "phaseChange.isCorrection"
    }
}
