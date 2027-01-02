package io.github.nolte.kamerplanter.feature.plants

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** What the page opens about a plant's phases, apart from the page's own ViewModel. */
class PhaseDialogs(val change: PhaseChangeViewModel, val history: PhaseHistoryViewModel) {

    internal fun rowActions(page: PlantDetailUiState): PhaseRowActions? = PhaseRowActions(
        onEdit = history::edit,
        onDelete = history::delete.takeIf { page.canDeletePhase },
    ).takeIf { page.canChangePhase }
}

@Composable
internal fun PhaseDialogs.Show(snackbars: SnackbarHostState) {
    PhaseChange(change, snackbars)
    PhaseHistory(history, snackbars)
}

/** The dialogue while it is open, and the word about a change that went through. */
@Composable
private fun PhaseChange(viewModel: PhaseChangeViewModel, snackbars: SnackbarHostState) {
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
