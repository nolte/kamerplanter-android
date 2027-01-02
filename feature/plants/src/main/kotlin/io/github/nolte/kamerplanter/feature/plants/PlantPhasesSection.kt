package io.github.nolte.kamerplanter.feature.plants

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nolte.kamerplanter.core.network.CurrentPhase
import io.github.nolte.kamerplanter.core.network.PlantPhase
import io.github.nolte.kamerplanter.core.network.PlantPhases
import java.time.LocalDate

/** The phase the plant stands in, what comes of it, and the ones it has been through. */
@Composable
internal fun Phases(standing: PlantPhase?, phases: PlantPhases) {
    val context = LocalContext.current
    val running = phases.running(standing)
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        if (running == null && phases.history.isEmpty()) {
            Text(
                text = stringResource(R.string.plants_section_phase_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        running?.let {
            val name = phaseLabel(it.name)
            val since = it.startedAt?.let { start ->
                stringResource(R.string.plants_phase_current_since, name, start.asLocalDate(context))
            } ?: name
            // Negative for a start the instance was given in the future, or later today.
            val days = phases.current?.daysInPhase?.takeIf { days -> days >= 0 }?.let { days ->
                pluralStringResource(R.plurals.plants_phase_days, days, days)
            }
            Text(
                text = listOfNotNull(since, days).joinToString(SEPARATOR),
                style = MaterialTheme.typography.bodyLarge,
            )
            phases.current?.let { current -> Outlook(current) }
        }
        phases.history.forEach { PastPhase(it) }
    }
}

/**
 * The running phase from the same answer as its days and its outlook.
 *
 * The plant carries it too, but arrives on its own: after a change, one of the two is the older
 * for a moment, and a new phase with the old one's days is a state the plant was never in.
 */
private fun PlantPhases.running(standing: PlantPhase?): PlantPhase? {
    val name = current?.name ?: return standing
    return history.firstOrNull { it.endedAt == null && !it.isUndone && it.name == name }
        // A plant that has left the garden has no open entry, and still says when it began.
        ?: standing?.takeIf { it.name == name }
        ?: PlantPhase(name = name, startedAt = null)
}

/** What the instance expects next. */
@Composable
private fun Outlook(current: CurrentPhase) {
    val context = LocalContext.current
    val harvest = current.expectedHarvestOn?.let { day ->
        // A day without a clock time, so it is compared as the calendar day it is.
        val isAhead = day.asLocalCalendarDay()?.isAfter(LocalDate.now()) == true
        val wording = when {
            isAhead -> R.string.plants_phase_harvest_expected
            current.isHarvestOpen -> R.string.plants_phase_harvest_open
            else -> R.string.plants_phase_harvest_due
        }
        stringResource(wording, day.asLocalDate(context))
    }
    listOfNotNull(
        current.nextPhase?.let { stringResource(R.string.plants_phase_next, phaseLabel(it)) },
        harvest,
    ).forEach { Text(text = it, style = MaterialTheme.typography.bodyMedium) }
}

@Composable
private fun PastPhase(phase: PlantPhase) {
    val context = LocalContext.current
    Text(
        text = listOfNotNull(
            phaseLabel(phase.name),
            stringResource(R.string.plants_phase_undone).takeIf { phase.isUndone },
            phase.startedAt?.asLocalDate(context),
            phase.endedAt?.asLocalDate(context),
            phase.durationDays?.let { pluralStringResource(R.plurals.plants_phase_days, it, it) },
            phase.reason?.let { phaseReasonLabel(it) },
        ).joinToString(SEPARATOR),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
}

/** The dialogue while it is open, and the word about a change that went through. */
@Composable
internal fun PhaseChange(viewModel: PhaseChangeViewModel, snackbars: SnackbarHostState) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (state.isOpen) {
        PhaseChangeDialog(
            state = state,
            actions = PhaseChangeActions(
                onSelect = viewModel::select,
                onReason = viewModel::writeReason,
                onCorrection = viewModel::setCorrection,
                onRetry = viewModel::loadTargets,
                onConfirm = viewModel::confirm,
                onDismiss = viewModel::dismiss,
            ),
        )
    }
    val done = stringResource(R.string.plants_phase_change_done)
    LaunchedEffect(state.isDone) {
        if (state.isDone) {
            snackbars.showSnackbar(done)
            viewModel.acknowledgeDone()
        }
    }
}
