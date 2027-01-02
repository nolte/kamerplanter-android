package io.github.nolte.kamerplanter.feature.plants

import androidx.annotation.StringRes
import io.github.nolte.kamerplanter.core.network.PhaseChangeOutcome
import io.github.nolte.kamerplanter.core.network.PhaseTarget
import io.github.nolte.kamerplanter.core.network.PhaseTargets

/** The dialogue a plant's phase is changed in. */
data class PhaseChangeState(
    val isOpen: Boolean = false,
    val targets: SectionState<PhaseTargets> = SectionState.Loading,
    /** Why [targets] failed, where this app has words of its own for it. */
    @param:StringRes val targetsFailure: Int? = null,
    val selectedKey: String? = null,
    val reason: String = "",
    /** The plant was recorded in the wrong phase, so the order of the phases does not bind. */
    val isCorrection: Boolean = false,
    val isSaving: Boolean = false,
    /** Why the last attempt did not go through; never [PhaseChangeOutcome.Done]. */
    val refusal: PhaseChangeOutcome? = null,
    /** A change went through and has not been announced yet. */
    val isDone: Boolean = false,
) {
    /** The chosen phase, as long as it is still on offer. */
    val selected: PhaseTarget?
        get() = targets.valueOrNull?.let { it.path + listOfNotNull(it.prematureBolting) }
            ?.firstOrNull { it.key == selectedKey }

    val canConfirm: Boolean get() = selected != null && !isSaving
}

/** The dialogue's callbacks, bundled — see [PlantListActions] for why. */
internal data class PhaseChangeActions(
    val onSelect: (PhaseTarget) -> Unit,
    val onReason: (String) -> Unit,
    val onCorrection: (Boolean) -> Unit,
    val onRetry: () -> Unit,
    val onConfirm: () -> Unit,
    val onDismiss: () -> Unit,
)
