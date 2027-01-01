package io.github.nolte.kamerplanter.feature.plants.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.nolte.kamerplanter.core.network.CATEGORY_WATERING_FORECAST
import io.github.nolte.kamerplanter.core.network.CalendarEntry
import io.github.nolte.kamerplanter.feature.plants.R
import java.time.LocalDate

@Composable
internal fun CalendarRowItem(row: CalendarRow, day: LocalDate, isPast: Boolean, onOpen: (CalendarEntry) -> Unit) {
    when (row) {
        is CalendarRow.Entry -> EntryRow(row.entry, isPast, onOpen, isExpected = row.isExpected)
        is CalendarRow.Forecasts -> ForecastsRow(row.entries, day, onOpen)
    }
}

/** What it is called, and beneath it what kind of thing it is and when. */
@Composable
private fun EntryRow(
    entry: CalendarEntry,
    isPast: Boolean,
    onOpen: (CalendarEntry) -> Unit,
    modifier: Modifier = Modifier,
    isExpected: Boolean = false,
) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.calendar_show_details)) { onOpen(entry) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = entry.label(context),
            style = MaterialTheme.typography.titleMedium,
            // Over and done with, against what is still to come (R7).
            color = with(MaterialTheme.colorScheme) { if (isPast) onSurfaceVariant else onSurface },
        )
        CategoryLine(
            category = entry.category,
            text = listOfNotNull(
                categoryLabel(context, entry.category),
                entry.timeLabel(context),
                stringResource(R.string.calendar_expected).takeIf { isExpected },
            ).joinToString(" · "),
        )
    }
}

/** What kind of thing it is, with the category's colour before it. */
@Composable
internal fun CategoryLine(category: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).background(categoryColor(category), CircleShape))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

/** One line for all of them; a tap lists the plants. Folded again on another day. */
@Composable
private fun ForecastsRow(entries: List<CalendarEntry>, day: LocalDate, onOpen: (CalendarEntry) -> Unit) {
    // The day and not a mere "open": a row scrolled away comes back with what the list saved for
    // its position, whatever day stands there by then.
    var openDay by rememberSaveable { mutableStateOf<String?>(null) }
    val isOpen = openDay == day.toString()
    val state = stringResource(if (isOpen) R.string.calendar_unfolded else R.string.calendar_folded)
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { openDay = if (isOpen) null else day.toString() }
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .semantics(mergeDescendants = true) { stateDescription = state },
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pluralStringResource(R.plurals.calendar_forecasts, entries.size, entries.size),
                    style = MaterialTheme.typography.titleMedium,
                )
                CategoryLine(
                    category = CATEGORY_WATERING_FORECAST,
                    text = categoryLabel(LocalContext.current, CATEGORY_WATERING_FORECAST),
                )
            }
            Icon(if (isOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
        }
        if (isOpen) entries.forEach { EntryRow(it, isPast = false, onOpen, modifier = Modifier.padding(start = 16.dp)) }
    }
}
