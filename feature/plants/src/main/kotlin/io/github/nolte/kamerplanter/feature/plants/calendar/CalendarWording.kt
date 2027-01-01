package io.github.nolte.kamerplanter.feature.plants.calendar

import android.content.Context
import android.text.format.DateFormat
import io.github.nolte.kamerplanter.core.network.CATEGORY_WATERING
import io.github.nolte.kamerplanter.core.network.CATEGORY_WATERING_FORECAST
import io.github.nolte.kamerplanter.core.network.CalendarEntry
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/**
 * What an entry is called.
 *
 * A watering by its plants: its own title says "Basil: Watering", and the category beside it
 * says the second half in the user's language. On anything else the title is the only place
 * that says what it is about.
 */
fun CalendarEntry.label(context: Context): String = when {
    plantNames.isNotEmpty() && category in WATERINGS -> plantNames.joinToString()
    else -> title.ifBlank { categoryLabel(context, category) }
}

private val WATERINGS = setOf(CATEGORY_WATERING, CATEGORY_WATERING_FORECAST)

/** The time of day in the user's notation, or `null` for a whole day. */
fun CalendarEntry.timeLabel(context: Context): String? =
    if (isAllDay) null else DateFormat.getTimeFormat(context).format(Date.from(start))

/** "January 2027", in the order the language has it. */
fun YearMonth.label(locale: Locale): String =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "LLLLyyyy"), locale).format(this)

/** "Friday, 1 January". */
fun LocalDate.longLabel(locale: Locale): String =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale).format(this)

/** "Friday, 1 January 2027": on its own, away from the month it belongs to. */
fun LocalDate.fullLabel(locale: Locale): String =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMMyyyy"), locale).format(this)
