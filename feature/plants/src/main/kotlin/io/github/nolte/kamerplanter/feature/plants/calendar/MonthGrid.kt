package io.github.nolte.kamerplanter.feature.plants.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.nolte.kamerplanter.feature.plants.R
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/** The month by name, the way to its neighbours, and the way back to today. */
@Composable
internal fun MonthHeader(state: CalendarState, actions: CalendarActions) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
    ) {
        IconButton(onClick = actions.onPreviousMonth) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.calendar_previous_month))
        }
        IconButton(onClick = actions.onNextMonth) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.calendar_next_month))
        }
        Text(
            text = state.month.label(currentLocale()),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics {
                heading()
                // The focus stays on the arrow that turned the month.
                liveRegion = LiveRegionMode.Polite
            },
        )
        TextButton(onClick = actions.onToday) { Text(stringResource(R.string.calendar_today)) }
    }
}

/** The days of the month in weeks, those in [marked] with a dot. Days of other months stay empty. */
@Composable
internal fun MonthGrid(
    state: CalendarState,
    marked: Map<LocalDate, List<CalendarRow>>,
    onSelect: (LocalDate) -> Unit,
) {
    val locale = currentLocale()
    val weekdays = weekdays(locale)
    Column(modifier = Modifier.padding(horizontal = 8.dp)) {
        Row {
            weekdays.forEach {
                Text(
                    text = it.getDisplayName(TextStyle.SHORT_STANDALONE, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    // Every day says its own weekday.
                    modifier = Modifier.weight(1f).clearAndSetSemantics {},
                )
            }
        }
        state.month.weeks(weekdays.first()).forEach { week ->
            Row {
                week.forEach { day ->
                    if (day == null) {
                        Spacer(modifier = Modifier.weight(1f))
                    } else {
                        Day(
                            day = day,
                            state = state,
                            count = marked[day].orEmpty().sumOf { it.size },
                            onSelect = onSelect,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Day(
    day: LocalDate,
    state: CalendarState,
    count: Int,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val isSelected = day == state.selected
    val isToday = day == state.today
    val content = when {
        isSelected -> colors.onPrimary
        isToday -> colors.primary
        else -> colors.onSurface
    }
    val description = listOfNotNull(
        day.longLabel(currentLocale()),
        stringResource(R.string.calendar_today).takeIf { isToday },
        pluralStringResource(R.plurals.calendar_entries, count, count).takeIf { count > 0 },
    ).joinToString()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .padding(2.dp)
            .heightIn(min = 48.dp)
            .clip(DAY_SHAPE)
            .background(if (isSelected) colors.primary else Color.Transparent)
            .border(1.dp, if (isToday) colors.primary else Color.Transparent, DAY_SHAPE)
            .selectable(selected = isSelected, role = Role.Button, onClick = { onSelect(day) })
            .semantics { contentDescription = description },
    ) {
        Text(
            text = day.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodyLarge,
            color = content,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(6.dp)
                .background(if (count > 0) content else Color.Transparent, CircleShape),
        )
    }
}

private val DAY_SHAPE = RoundedCornerShape(12.dp)

private val CalendarRow.size: Int
    get() = when (this) {
        is CalendarRow.Entry -> 1
        is CalendarRow.Forecasts -> entries.size
    }

@Composable
internal fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

/** The days of the week, beginning with the one the region begins with. */
private fun weekdays(locale: Locale): List<DayOfWeek> =
    WeekFields.of(locale).firstDayOfWeek.let { first -> List(DayOfWeek.entries.size) { first.plus(it.toLong()) } }

/** The month in rows of a week; `null` where a day belongs to another month. */
internal fun YearMonth.weeks(firstDay: DayOfWeek): List<List<LocalDate?>> {
    val week = DayOfWeek.entries.size
    val before = Math.floorMod(atDay(1).dayOfWeek.value - firstDay.value, week)
    val cells = List(before) { null } + (1..lengthOfMonth()).map(::atDay)
    return cells.chunked(week).map { it + List(week - it.size) { null } }
}
