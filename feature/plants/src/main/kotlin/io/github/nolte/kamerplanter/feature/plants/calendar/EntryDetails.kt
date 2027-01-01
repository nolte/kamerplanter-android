package io.github.nolte.kamerplanter.feature.plants.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nolte.kamerplanter.core.network.CATEGORY_PHASE
import io.github.nolte.kamerplanter.core.network.CalendarEntry
import io.github.nolte.kamerplanter.feature.plants.R
import java.time.LocalDate
import java.time.ZoneId

/** All the instance says about an entry, and the way to its plant where it names one (R10, R11). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EntryDetails(
    entry: CalendarEntry,
    today: LocalDate,
    onDismiss: () -> Unit,
    onOpenPlant: (String) -> Unit,
) {
    val context = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Half open it could hide the way to the plant beneath a long description.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        ) {
            Text(
                text = entry.label(context),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            CategoryLine(entry.category, categoryLabel(context, entry.category))
            Text(whenLabel(entry, today))
            endLabel(entry, today)?.let { Text(it) }
            if (entry.description.isNotBlank()) Text(entry.description)
            entry.plantKey?.let { key ->
                Button(onClick = { onOpenPlant(key) }) { Text(stringResource(R.string.message_open_plant)) }
            }
        }
    }
}

/** The day, and the time where there is one. */
@Composable
private fun whenLabel(entry: CalendarEntry, today: LocalDate): String {
    val day = entry.day(ZoneId.systemDefault())
    return listOfNotNull(
        day.fullLabel(currentLocale()),
        entry.timeLabel(LocalContext.current),
        stringResource(R.string.calendar_expected).takeIf { entry.category == CATEGORY_PHASE && day > today },
    ).joinToString(" · ")
}

/** When a phase ends: until then an estimate, just as its beginning was (R9). */
@Composable
private fun endLabel(entry: CalendarEntry, today: LocalDate): String? {
    if (entry.category != CATEGORY_PHASE) return null
    val day = entry.lastDay(ZoneId.systemDefault())
    return when {
        day == null -> null
        day > today -> stringResource(R.string.calendar_ends_expected, day.fullLabel(currentLocale()))
        day == today -> stringResource(R.string.calendar_ends_today)
        else -> stringResource(R.string.calendar_ended, day.fullLabel(currentLocale()))
    }
}
