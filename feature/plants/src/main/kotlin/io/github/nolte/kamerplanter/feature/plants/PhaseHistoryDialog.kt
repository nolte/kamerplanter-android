package io.github.nolte.kamerplanter.feature.plants

import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nolte.kamerplanter.core.network.PhaseChangeOutcome
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime

/** The dialogue about one entry while there is one, and the word about what went through. */
@Composable
internal fun PhaseHistory(viewModel: PhaseHistoryViewModel, snackbars: SnackbarHostState) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    PhaseHistoryDialog(
        state = state,
        actions = PhaseHistoryActions(
            onMoveStart = viewModel::moveStart,
            onMoveEnd = viewModel::moveEnd,
            onConfirm = viewModel::confirm,
            onDismiss = viewModel::dismiss,
        ),
    )
    val done = state.done?.let { stringResource(it) }
    LaunchedEffect(done) {
        if (done != null) {
            snackbars.showSnackbar(done)
            viewModel.acknowledgeDone()
        }
    }
}

internal class PhaseHistoryActions(
    val onMoveStart: (ZonedDateTime) -> Unit,
    val onMoveEnd: (ZonedDateTime) -> Unit,
    val onConfirm: () -> Unit,
    val onDismiss: () -> Unit,
)

@Composable
internal fun PhaseHistoryDialog(state: PhaseHistoryState, actions: PhaseHistoryActions) {
    val task = state.task ?: return
    AlertDialog(
        onDismissRequest = actions.onDismiss,
        title = { Text(stringResource(task.titleRes(), phaseLabel(task.entry.name))) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (val refusal = state.refusal) {
                    null -> Unit
                    is PhaseChangeOutcome.Conflict ->
                        RefusalText(stringResource(R.string.plants_phase_entry_conflict))
                    PhaseChangeOutcome.Unanswered ->
                        RefusalText(stringResource(R.string.plants_phase_entry_unanswered))
                    else -> Refusal(refusal)
                }
                when (task) {
                    is PhaseHistoryTask.Edit ->
                        Dates(task, isEnabled = !state.isSaving && !state.isOutdated, actions = actions)
                    is PhaseHistoryTask.Delete -> Text(stringResource(task.consequenceRes()))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = actions.onConfirm, enabled = state.canConfirm) {
                Text(stringResource(task.confirmRes()))
            }
        },
        dismissButton = {
            TextButton(onClick = actions.onDismiss, enabled = !state.isSaving) {
                // Nothing is left to cancel once the entry has to be looked at again.
                val wording = if (state.isOutdated) R.string.plants_dismiss else R.string.plants_note_cancel
                Text(stringResource(wording))
            }
        },
    )
}

private fun PhaseHistoryTask.titleRes(): Int = when (this) {
    is PhaseHistoryTask.Edit -> R.string.plants_phase_dates_title
    is PhaseHistoryTask.Delete -> R.string.plants_phase_delete_title
}

private fun PhaseHistoryTask.confirmRes(): Int = when (this) {
    is PhaseHistoryTask.Edit -> R.string.plants_note_save
    is PhaseHistoryTask.Delete -> R.string.plants_entry_delete
}

/** Deleting the running phase moves the plant, deleting a past one does not. */
private fun PhaseHistoryTask.Delete.consequenceRes(): Int = when {
    entry.endedAt != null -> R.string.plants_phase_delete_past
    isOnly -> R.string.plants_phase_delete_only
    else -> R.string.plants_phase_delete_running
}

@Composable
private fun Dates(task: PhaseHistoryTask.Edit, isEnabled: Boolean, actions: PhaseHistoryActions) {
    task.startedAt?.let { Moment(R.string.plants_phase_start, it, isEnabled, actions.onMoveStart) }
    task.endedAt?.let { Moment(R.string.plants_phase_end, it, isEnabled, actions.onMoveEnd) }
}

private enum class Picking(val format: Int) {
    DATE(DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_ABBREV_MONTH),
    TIME(DateUtils.FORMAT_SHOW_TIME),
}

/** One moment, its day and its time each behind a button of their own. */
@Composable
private fun Moment(@StringRes label: Int, value: ZonedDateTime, isEnabled: Boolean, onMove: (ZonedDateTime) -> Unit) {
    var picking by remember { mutableStateOf<Picking?>(null) }
    val name = stringResource(label)
    Column {
        Text(name, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Picking.entries.forEach { part ->
                val shown =
                    DateUtils.formatDateTime(LocalContext.current, value.toInstant().toEpochMilli(), part.format)
                OutlinedButton(
                    onClick = { picking = part },
                    enabled = isEnabled,
                    // Two dates stand below each other; on its own, a day does not say which.
                    modifier = Modifier.semantics { contentDescription = "$name: $shown" },
                ) { Text(shown) }
            }
        }
    }
    val onPicked = { moment: ZonedDateTime ->
        picking = null
        onMove(moment)
    }
    when (picking) {
        Picking.DATE -> DayPicker(value, onPicked, onDismiss = { picking = null })
        Picking.TIME -> TimeOfDayPicker(value, onPicked, onDismiss = { picking = null })
        null -> Unit
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayPicker(value: ZonedDateTime, onPicked: (ZonedDateTime) -> Unit, onDismiss: () -> Unit) {
    // The picker counts in UTC days, whatever the time zone of the reader.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = value.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            PickButton {
                val day = state.selectedDateMillis
                    ?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                if (day == null) onDismiss() else onPicked(value.with(day))
            }
        },
        dismissButton = { DismissButton(onDismiss) },
    ) { DatePicker(state = state) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeOfDayPicker(value: ZonedDateTime, onPicked: (ZonedDateTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour = value.hour, initialMinute = value.minute)
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state = state) },
        confirmButton = {
            PickButton {
                val isSame = state.hour == value.hour && state.minute == value.minute
                // The seconds are not shown, so they are only dropped with a time that was chosen.
                onPicked(if (isSame) value else value.with(LocalTime.of(state.hour, state.minute)))
            }
        },
        dismissButton = { DismissButton(onDismiss) },
    )
}

@Composable
private fun PickButton(onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(stringResource(R.string.plants_add_date_confirm)) }
}

@Composable
private fun DismissButton(onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(stringResource(R.string.plants_add_date_dismiss)) }
}
