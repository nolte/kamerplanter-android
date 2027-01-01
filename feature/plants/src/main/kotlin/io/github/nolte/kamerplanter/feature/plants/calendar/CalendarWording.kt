package io.github.nolte.kamerplanter.feature.plants.calendar

import android.content.Context
import android.text.format.DateFormat
import io.github.nolte.kamerplanter.core.network.CATEGORY_PHASE
import io.github.nolte.kamerplanter.core.network.CATEGORY_WATERING_FORECAST
import io.github.nolte.kamerplanter.core.network.CalendarEntry
import io.github.nolte.kamerplanter.feature.plants.R
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/** A category in the user's language, or as the instance spells it where this build has no word for it (R14). */
fun categoryLabel(context: Context, category: String): String =
    CATEGORY_LABELS[category]?.let(context::getString)
        ?: category.ifBlank { context.getString(R.string.calendar_category_custom) }

/**
 * What an entry is called.
 *
 * By its plants where the instance names them: its own title says "Basil: Watering", and the
 * category beside it says the second half in the user's language. A phase keeps its title,
 * which is the only place that says which phase.
 */
fun CalendarEntry.label(context: Context): String = when {
    plantNames.isNotEmpty() && category != CATEGORY_PHASE -> plantNames.joinToString()
    else -> title.ifBlank { categoryLabel(context, category) }
}

/** The time of day in the user's notation, or `null` for a whole day. */
fun CalendarEntry.timeLabel(context: Context): String? =
    if (isAllDay) null else DateFormat.getTimeFormat(context).format(Date.from(start))

/** "January 2027", in the order the language has it. */
fun YearMonth.label(locale: Locale): String =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "LLLLyyyy"), locale).format(this)

/** "Friday, 1 January". */
fun LocalDate.longLabel(locale: Locale): String =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale).format(this)

private val CATEGORY_LABELS = mapOf(
    "training" to R.string.calendar_category_training,
    "pruning" to R.string.calendar_category_pruning,
    "transplanting" to R.string.calendar_category_transplanting,
    // Waterings done arrive under it, with or without fertiliser.
    "feeding" to R.string.calendar_category_feeding,
    "ipm" to R.string.calendar_category_ipm,
    "harvest" to R.string.calendar_category_harvest,
    "maintenance" to R.string.calendar_category_maintenance,
    "tank_maintenance" to R.string.calendar_category_tank_maintenance,
    CATEGORY_PHASE to R.string.calendar_category_phase,
    CATEGORY_WATERING_FORECAST to R.string.calendar_category_watering_forecast,
    // Every task without a category of its own, care tasks included.
    "custom" to R.string.calendar_category_custom,
)
