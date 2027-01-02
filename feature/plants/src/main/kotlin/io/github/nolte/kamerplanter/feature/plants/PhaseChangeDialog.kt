package io.github.nolte.kamerplanter.feature.plants

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nolte.kamerplanter.core.network.PhaseChangeOutcome
import io.github.nolte.kamerplanter.core.network.PhaseTargets

/**
 * Chooses the phase a plant moves to.
 *
 * A refusal is stated in here and not in the page's snackbar: the snackbar sits behind the
 * dialogue, and the choice that was refused is the one the reader is about to change.
 */
@Composable
internal fun PhaseChangeDialog(state: PhaseChangeState, actions: PhaseChangeActions) {
    val targets = state.targets.valueOrNull
    val hasChoice = targets != null && !targets.isOffPath &&
        (targets.path.isNotEmpty() || targets.prematureBolting != null)
    AlertDialog(
        onDismissRequest = actions.onDismiss,
        title = { Text(stringResource(R.string.plants_phase_change)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Outside what scrolls: the button that was refused is reached from the end of
                // a list that can be longer than the screen.
                state.refusal?.let { Refusal(it) }
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) { Targets(state, hasChoice, actions) }
            }
        },
        confirmButton = {
            if (hasChoice) {
                TextButton(onClick = actions.onConfirm, enabled = state.canConfirm) {
                    Text(stringResource(state.confirmRes()))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = actions.onDismiss, enabled = !state.isSaving) {
                Text(stringResource(if (hasChoice) R.string.plants_note_cancel else R.string.plants_dismiss))
            }
        },
    )
}

@Composable
private fun ColumnScope.Targets(state: PhaseChangeState, hasChoice: Boolean, actions: PhaseChangeActions) {
    when (val loaded = state.targets) {
        SectionState.Loading -> {
            val label = stringResource(R.string.plants_phase_targets_loading)
            CircularProgressIndicator(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .semantics { contentDescription = label },
            )
        }

        is SectionState.Failed -> TargetsFailed(
            reason = state.targetsFailure?.let { stringResource(it) } ?: loaded.reason,
            onRetry = actions.onRetry,
        )

        is SectionState.Loaded -> when {
            loaded.value.isOffPath -> Text(stringResource(R.string.plants_phase_off_path))
            !hasChoice -> Text(stringResource(R.string.plants_phase_targets_empty))
            else -> ChangeForm(loaded.value, state, actions)
        }
    }
}

private fun PhaseChangeState.confirmRes(): Int = when {
    isSaving -> R.string.plants_phase_changing
    isCorrection -> R.string.plants_phase_confirm_correction
    else -> R.string.plants_phase_confirm
}

@Composable
private fun TargetsFailed(reason: String, onRetry: () -> Unit) {
    Column {
        Text(stringResource(R.string.plants_phase_targets_failed), color = MaterialTheme.colorScheme.error)
        Text(
            text = reason,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 4.dp),
        )
        TextButton(onClick = onRetry) { Text(stringResource(R.string.plants_failed_retry)) }
    }
}

@Composable
private fun ChangeForm(targets: PhaseTargets, state: PhaseChangeState, actions: PhaseChangeActions) {
    Text(stringResource(R.string.plants_phase_target), style = MaterialTheme.typography.titleSmall)
    Column(modifier = Modifier.selectableGroup()) {
        targets.path.forEach { target ->
            TargetRow(
                label = phaseLabel(target),
                detail = target.typicalDays?.let { pluralStringResource(R.plurals.plants_phase_days, it, it) },
                isSelected = state.selected == target,
                isEnabled = !state.isSaving,
                onSelect = { actions.onSelect(target) },
            )
        }
        targets.prematureBolting?.let { bolting ->
            HorizontalDivider()
            TargetRow(
                label = stringResource(R.string.plants_phase_bolting),
                // Said before it is chosen: this one cannot be taken back in here.
                detail = stringResource(R.string.plants_phase_bolting_hint),
                isSelected = state.selected == bolting,
                isEnabled = !state.isSaving,
                onSelect = { actions.onSelect(bolting) },
            )
        }
    }
    OutlinedTextField(
        value = state.reason,
        onValueChange = actions.onReason,
        label = { Text(stringResource(R.string.plants_phase_reason_hint)) },
        enabled = !state.isSaving,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    CorrectionSwitch(state, actions.onCorrection)
}

@Composable
private fun TargetRow(
    label: String,
    detail: String?,
    isSelected: Boolean,
    isEnabled: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(
                selected = isSelected,
                enabled = isEnabled,
                role = Role.RadioButton,
                onClick = onSelect,
            ),
    ) {
        RadioButton(selected = isSelected, onClick = null, enabled = isEnabled)
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            detail?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CorrectionSwitch(state: PhaseChangeState, onCorrection: (Boolean) -> Unit) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(
                    value = state.isCorrection,
                    enabled = !state.isSaving,
                    role = Role.Switch,
                    onValueChange = onCorrection,
                ),
        ) {
            Text(stringResource(R.string.plants_phase_correct), modifier = Modifier.weight(1f))
            Switch(checked = state.isCorrection, onCheckedChange = null, enabled = !state.isSaving)
        }
        if (state.isCorrection) {
            Text(
                text = stringResource(R.string.plants_phase_correct_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/** Why the change did not go through, and the way on where there is one. */
@Composable
internal fun Refusal(refusal: PhaseChangeOutcome) {
    val message = when (refusal) {
        PhaseChangeOutcome.Done -> return
        PhaseChangeOutcome.Unauthorized -> stringResource(R.string.plants_rejected_body)
        PhaseChangeOutcome.NotPermitted -> stringResource(R.string.plants_action_not_permitted)
        is PhaseChangeOutcome.RunOwned -> stringResource(R.string.plants_phase_run_owned)
        is PhaseChangeOutcome.Conflict -> stringResource(R.string.plants_phase_conflict)
        PhaseChangeOutcome.Unanswered -> stringResource(R.string.plants_phase_unanswered)
        is PhaseChangeOutcome.Failed -> refusal.reason
    }
    val browser = LocalUriHandler.current
    Column {
        RefusalText(message)
        (refusal as? PhaseChangeOutcome.RunOwned)?.runUrl?.let { url ->
            // A phone without a browser throws here, and there is nothing else to offer it.
            TextButton(onClick = { runCatching { browser.openUri(url) } }) {
                Text(stringResource(R.string.plants_phase_open_run))
            }
        }
    }
}

@Composable
internal fun RefusalText(message: String) {
    Text(
        text = message,
        color = MaterialTheme.colorScheme.error,
        // It appears above the button that was just pressed, where a screen reader is not.
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}
