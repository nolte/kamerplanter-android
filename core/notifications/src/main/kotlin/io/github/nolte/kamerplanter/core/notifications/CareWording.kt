package io.github.nolte.kamerplanter.core.notifications

import android.content.Context
import android.text.format.DateUtils
import androidx.annotation.StringRes
import java.time.LocalDate
import java.time.ZoneId

/**
 * A kind of care in the user's language, the same in a notification and in the app.
 *
 * All thirteen `reminder_type` values the backend defines, not the four that happened to be
 * needed first. The other nine fell to the catch-all — and the catch-all reads "needs
 * attention", which is both vaguer and more alarming than the named tasks it stood in for: a
 * humidity check announced itself as more serious than an overdue watering. The catch-all
 * stays for a type a later release adds (R-COMPAT-3), which is what it is for.
 */
@StringRes
fun careLabelRes(kind: String?): Int = CARE_LABELS[kind] ?: R.string.care_other

/**
 * The date, abbreviated, and without the year when it is this one.
 *
 * Left in full, "Überfällig seit 10.08.2026" wrapped the badge onto a second line for most
 * plants — four characters of year, on every row, saying what the reader already knows.
 * [DateUtils] rather than a hand-built pattern because dropping a year from a date format is
 * locale-specific work: the platform already knows where the year sits in each one.
 */
fun LocalDate.asShortDate(context: Context): String {
    val millis = atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    var flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
    if (year == LocalDate.now().year) flags = flags or DateUtils.FORMAT_NO_YEAR
    return DateUtils.formatDateTime(context, millis, flags)
}

/** Every `reminder_type` the backend defines, in the order its own enum lists them. */
private val CARE_LABELS = mapOf(
    "watering" to R.string.care_watering,
    "fertilizing" to R.string.care_fertilizing,
    "repotting" to R.string.care_repotting,
    "pest_check" to R.string.care_pest_check,
    "location_check" to R.string.care_location_check,
    "humidity_check" to R.string.care_humidity_check,
    "deadheading" to R.string.care_deadheading,
    "tuber_dig" to R.string.care_tuber_dig,
    "storage_check" to R.string.care_storage_check,
    "spring_uncover" to R.string.care_spring_uncover,
    "winter_protection" to R.string.care_winter_protection,
    "dormancy_health_check" to R.string.care_dormancy_health_check,
    "quarter_climate_check" to R.string.care_quarter_climate_check,
)
