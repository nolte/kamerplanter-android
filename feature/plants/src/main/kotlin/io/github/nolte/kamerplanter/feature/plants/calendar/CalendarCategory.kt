package io.github.nolte.kamerplanter.feature.plants.calendar

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.nolte.kamerplanter.core.network.CATEGORY_PHASE
import io.github.nolte.kamerplanter.core.network.CATEGORY_WATERING
import io.github.nolte.kamerplanter.core.network.CATEGORY_WATERING_FORECAST
import io.github.nolte.kamerplanter.feature.plants.R

/**
 * How the app names and colours a category.
 *
 * The colours are the app's own: the instance sends one per entry, without regard to the theme
 * it will be seen in (R13). They only support the name, which always stands beside them.
 */
internal data class CalendarCategory(@StringRes val label: Int, val onLight: Color, val onDark: Color)

/** A category in the user's language, or as the instance spells it where this build has no word for it (R14). */
fun categoryLabel(context: Context, category: String): String =
    CATEGORIES[category]?.let { context.getString(it.label) }
        ?: category.ifBlank { context.getString(R.string.calendar_category_custom) }

/** The colour of a category in the current theme; neutral for one this build does not know. */
@Composable
internal fun categoryColor(category: String): Color {
    val colors = MaterialTheme.colorScheme
    val known = CATEGORIES[category] ?: return colors.onSurfaceVariant
    return if (colors.surface.luminance() < HALF) known.onDark else known.onLight
}

private const val HALF = 0.5f

// A palette: the constant a number would be drawn out into is the entry it stands in.
@Suppress("MagicNumber")
internal val CATEGORIES: Map<String, CalendarCategory> = mapOf(
    "training" to CalendarCategory(R.string.calendar_category_training, Color(0xFF6750A4), Color(0xFFCFBCFF)),
    "pruning" to CalendarCategory(R.string.calendar_category_pruning, Color(0xFF006D3C), Color(0xFF7ADB9A)),
    "transplanting" to
        CalendarCategory(R.string.calendar_category_transplanting, Color(0xFF795548), Color(0xFFD7B7A5)),
    CATEGORY_WATERING to CalendarCategory(R.string.calendar_category_feeding, Color(0xFF0061A4), Color(0xFF9ECAFF)),
    "ipm" to CalendarCategory(R.string.calendar_category_ipm, Color(0xFFBA1A1A), Color(0xFFFF8A80)),
    "harvest" to CalendarCategory(R.string.calendar_category_harvest, Color(0xFFA84A00), Color(0xFFFFA04D)),
    "maintenance" to CalendarCategory(R.string.calendar_category_maintenance, Color(0xFF4E6A00), Color(0xFFB5D159)),
    "tank_maintenance" to
        CalendarCategory(R.string.calendar_category_tank_maintenance, Color(0xFF00838F), Color(0xFF4DD0E1)),
    CATEGORY_PHASE to CalendarCategory(R.string.calendar_category_phase, Color(0xFFB3005E), Color(0xFFFF8AC0)),
    CATEGORY_WATERING_FORECAST to
        CalendarCategory(R.string.calendar_category_watering_forecast, Color(0xFF4355B9), Color(0xFFBAC3FF)),
    // Every task without a category of its own, care tasks included.
    "custom" to CalendarCategory(R.string.calendar_category_custom, Color(0xFF8B3E96), Color(0xFFF6ADFD)),
)
