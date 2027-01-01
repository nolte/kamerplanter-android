package io.github.nolte.kamerplanter.feature.plants.calendar

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nolte.kamerplanter.core.network.CalendarEntry
import io.github.nolte.kamerplanter.feature.plants.CenteredMessage
import io.github.nolte.kamerplanter.feature.plants.R
import io.github.nolte.kamerplanter.feature.plants.ToggleChip
import java.time.LocalDate

/** A month of the garden and what stands on one of its days (R-13). */
@Composable
fun CalendarScreen(
    onOpenSettings: () -> Unit,
    onOpenPlant: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CalendarViewModel = hiltViewModel(),
) {
    LifecycleResumeEffect(viewModel) {
        viewModel.onShown()
        onPauseOrDispose {}
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    CalendarView(
        state = state,
        actions = CalendarActions(
            onPreviousMonth = viewModel::previousMonth,
            onNextMonth = viewModel::nextMonth,
            onToday = viewModel::showToday,
            onSelect = viewModel::select,
            onOpen = viewModel::open,
            onClose = viewModel::close,
            onToggle = viewModel::toggle,
            onRefresh = viewModel::refresh,
            onRetry = viewModel::retry,
            onOpenSettings = onOpenSettings,
            onOpenPlant = onOpenPlant,
        ),
        modifier = modifier,
    )
}

/** The view's callbacks, bundled, as "Today" bundles its own. */
data class CalendarActions(
    val onPreviousMonth: () -> Unit,
    val onNextMonth: () -> Unit,
    val onToday: () -> Unit,
    val onSelect: (LocalDate) -> Unit,
    val onOpen: (CalendarEntry) -> Unit,
    val onClose: () -> Unit,
    val onToggle: (category: String) -> Unit,
    val onRefresh: () -> Unit,
    val onRetry: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenPlant: (String) -> Unit,
)

@Composable
internal fun CalendarView(state: CalendarState, actions: CalendarActions, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize()) {
        when (val content = state.content) {
            CalendarContent.NotConnected -> CenteredMessage(
                title = stringResource(R.string.plants_not_connected_title),
                body = stringResource(R.string.calendar_not_connected_body),
                actionLabel = stringResource(R.string.plants_not_connected_action),
                onAction = actions.onOpenSettings,
            )
            // Another month would be refused just the same, so there is nothing to browse.
            is CalendarContent.Failed if content.credentialRejected -> CenteredMessage(
                title = stringResource(R.string.plants_rejected_title),
                body = stringResource(R.string.plants_rejected_body),
                actionLabel = stringResource(R.string.plants_not_connected_action),
                onAction = actions.onOpenSettings,
            )
            else -> Month(state, actions)
        }
    }
}

/**
 * The grid and the day beneath it, in one list: on a low window or with a large font the grid
 * alone can fill the screen, and has to scroll away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Month(state: CalendarState, actions: CalendarActions) {
    val days = state.content as? CalendarContent.Days
    state.opened?.let { entry ->
        EntryDetails(
            entry = entry,
            today = state.today,
            onDismiss = actions.onClose,
            // Gone by the time Back returns here: the user went on from it.
            onOpenPlant = {
                actions.onClose()
                actions.onOpenPlant(it)
            },
        )
    }
    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = actions.onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item(key = "month") { MonthHeader(state, actions) }
            item(key = "grid") { MonthGrid(state, marked = days?.rows.orEmpty(), onSelect = actions.onSelect) }
            if (days != null && days.categories.isNotEmpty()) {
                item(key = "filter") { CategoryChips(days.categories, actions.onToggle) }
            }
            item(key = "divider") { HorizontalDivider(modifier = Modifier.padding(top = 8.dp)) }
            when {
                days != null -> day(state, days, onOpen = actions.onOpen)
                state.content is CalendarContent.Failed -> item(key = "failed") { LoadFailed(actions.onRetry) }
                else -> item(key = "loading") { Loading() }
            }
        }
    }
}

private fun LazyListScope.day(state: CalendarState, days: CalendarContent.Days, onOpen: (CalendarEntry) -> Unit) {
    val rows = days.rows[state.selected].orEmpty()
    item(key = "day") {
        Text(
            text = state.selected.longLabel(currentLocale()),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
                .semantics { heading() },
        )
    }
    if (rows.isEmpty()) {
        item(key = "empty") {
            Text(
                text = stringResource(
                    when {
                        // Said of the month first: there is no other day to turn to.
                        days.rows.isEmpty() && days.filteredDays.isNotEmpty() -> R.string.calendar_month_filtered
                        state.selected in days.filteredDays -> R.string.calendar_day_filtered
                        else -> R.string.calendar_day_empty
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
    // No key: the instance does not promise that its ids are unique, and a duplicate crashes.
    items(rows, contentType = { it::class }) { row ->
        CalendarRowItem(row, day = state.selected, isPast = state.selected < state.today, onOpen = onOpen)
        HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
    }
}

/** One chip for each category; a tap hides its entries or brings them back. */
@Composable
private fun CategoryChips(categories: List<CategoryChoice>, onToggle: (String) -> Unit) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        categories.forEach { (category, isVisible) ->
            ToggleChip(categoryLabel(context, category), selected = isVisible, onToggle = { onToggle(category) })
        }
    }
}

@Composable
private fun Loading() {
    val description = stringResource(R.string.calendar_loading)
    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(modifier = Modifier.semantics { contentDescription = description })
    }
}

@Composable
private fun LoadFailed(onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.calendar_failed_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Text(
            text = stringResource(R.string.plants_failed_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        TextButton(onClick = onRetry) { Text(stringResource(R.string.plants_failed_retry)) }
    }
}
