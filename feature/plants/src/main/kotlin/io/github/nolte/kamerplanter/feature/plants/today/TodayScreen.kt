package io.github.nolte.kamerplanter.feature.plants.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nolte.kamerplanter.core.network.DueCare
import io.github.nolte.kamerplanter.feature.plants.CareBadge
import io.github.nolte.kamerplanter.feature.plants.CenteredMessage
import io.github.nolte.kamerplanter.feature.plants.R

/**
 * The Today tab: every open care reminder of every plant, most urgent first.
 *
 * Read-only in this form — a row opens the plant, where the reminder can be confirmed.
 */
@Composable
fun TodayScreen(
    onOpenSettings: () -> Unit,
    onOpenPlant: (plantKey: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TodayViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Every time the tab comes into view, not once: the destination's lifecycle resumes when
    // the tab is selected and again when the app returns to the foreground on it, and both
    // are moments at which what was due may no longer be.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onShown() }
    TodayContent(
        state = state,
        actions = TodayActions(
            onRetry = viewModel::retry,
            onRefresh = viewModel::refresh,
            onOpenSettings = onOpenSettings,
            onOpenPlant = onOpenPlant,
        ),
        modifier = modifier,
    )
}

/** The tab's callbacks, bundled, as the plant list bundles its own. */
data class TodayActions(
    val onRetry: () -> Unit,
    val onRefresh: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenPlant: (plantKey: String) -> Unit,
)

@Composable
internal fun TodayContent(
    state: TodayState,
    actions: TodayActions,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (state) {
            TodayState.Loading -> CenteredMessage(
                title = stringResource(R.string.today_loading),
                showProgress = true,
            )
            TodayState.NotConnected -> CenteredMessage(
                title = stringResource(R.string.plants_not_connected_title),
                body = stringResource(R.string.today_not_connected_body),
                actionLabel = stringResource(R.string.plants_not_connected_action),
                onAction = actions.onOpenSettings,
            )
            // A refused credential cannot be retried into working — the way out is Settings.
            is TodayState.Failed -> if (state.credentialRejected) {
                CenteredMessage(
                    title = stringResource(R.string.plants_rejected_title),
                    body = stringResource(R.string.plants_rejected_body),
                    actionLabel = stringResource(R.string.plants_not_connected_action),
                    onAction = actions.onOpenSettings,
                )
            } else {
                CenteredMessage(
                    title = stringResource(R.string.today_failed_title),
                    body = stringResource(R.string.plants_failed_body),
                    actionLabel = stringResource(R.string.plants_failed_retry),
                    onAction = actions.onRetry,
                )
            }
            is TodayState.NothingDue -> Refreshable(state.refreshing, actions.onRefresh) {
                // A lazy list of one, because pull-to-refresh needs something scrollable
                // under the finger and the message still has to sit in the middle.
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item {
                        Box(modifier = Modifier.fillParentMaxSize()) {
                            CenteredMessage(
                                title = stringResource(R.string.today_nothing_due_title),
                                body = stringResource(R.string.today_nothing_due_body),
                            )
                        }
                    }
                }
            }
            is TodayState.Content -> Refreshable(state.refreshing, actions.onRefresh) {
                DueCareList(state.sections, actions.onOpenPlant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Refreshable(refreshing: Boolean, onRefresh: () -> Unit, content: @Composable () -> Unit) {
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) { content() }
}

@Composable
private fun DueCareList(sections: List<TodaySection>, onOpenPlant: (String) -> Unit) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        sections.forEach { section ->
            item(key = section.urgency.name, contentType = "header") {
                SectionHeader(section.urgency)
            }
            // No key on purpose. The obvious one — plant and kind of care — is not something
            // the contract promises to be unique, and a duplicate key crashes the list; the
            // rows carry no state a key would have to preserve.
            items(items = section.reminders, contentType = { "reminder" }) { reminder ->
                DueCareRow(reminder, onClick = { onOpenPlant(reminder.plantKey) })
                HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
            }
        }
    }
}

@Composable
private fun SectionHeader(urgency: Urgency) {
    val label = when (urgency) {
        Urgency.OVERDUE -> R.string.today_section_overdue
        Urgency.DUE_TODAY -> R.string.today_section_due_today
        Urgency.UPCOMING -> R.string.today_section_upcoming
    }
    Text(
        text = stringResource(label),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp)
            // So a screen reader can jump between the groups rather than walk every row.
            .semantics { heading() },
    )
}

/**
 * One reminder: whose it is, then what it is and when.
 *
 * The badge is the plant list's own, so a watering that is three days late looks the same here
 * as on the row it also appears on. One node for a screen reader, for the reason a plant row
 * is: read as fragments, the task arrives detached from the plant it belongs to.
 */
@Composable
private fun DueCareRow(reminder: DueCare, onClick: () -> Unit) {
    val name = reminder.plantName ?: stringResource(R.string.today_unnamed_plant)
    val openLabel = stringResource(R.string.plants_open_description, name)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = openLabel, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        reminder.species?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        CareBadge(action = reminder.action, modifier = Modifier.padding(top = 6.dp))
    }
}
