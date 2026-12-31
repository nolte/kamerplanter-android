package io.github.nolte.kamerplanter.core.notifications

import io.github.nolte.kamerplanter.core.network.QuietHours
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** What the instance itself starts from, for as long as it never told this app otherwise. */
val DEFAULT_QUIET_HOURS = QuietHours(
    enabled = true,
    start = LocalTime.parse("22:00"),
    end = LocalTime.parse("07:00"),
    zone = ZoneId.of("Europe/Berlin"),
)

/** Whether [moment] falls into the quiet hours, which usually reach across midnight. */
fun QuietHours.cover(moment: Instant): Boolean {
    if (!enabled) return false
    val time = moment.atZone(zone).toLocalTime()
    return if (start <= end) time >= start && time < end else time >= start || time < end
}
