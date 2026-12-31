package io.github.nolte.kamerplanter.core.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

class QuietHoursTest {

    /** 22:00 to 07:00 in Berlin, one hour ahead of UTC in winter. */
    @Test
    fun `reach across midnight, in their own time zone`() {
        val covered = listOf("20:59", "21:00", "23:30", "05:59", "06:00")
            .associateWith { DEFAULT_QUIET_HOURS.cover(Instant.parse("2026-12-31T$it:00Z")) }

        assertEquals(
            mapOf("20:59" to false, "21:00" to true, "23:30" to true, "05:59" to true, "06:00" to false),
            covered,
        )
    }

    @Test
    fun `can lie within a day`() {
        val siesta = DEFAULT_QUIET_HOURS.copy(
            start = LocalTime.of(13, 0),
            end = LocalTime.of(15, 0),
            zone = ZoneId.of("UTC"),
        )

        assertEquals(
            listOf(false, true, false),
            listOf("12:59", "13:00", "15:00").map { siesta.cover(Instant.parse("2026-12-31T$it:00Z")) },
        )
    }

    @Test
    fun `cover nothing while switched off`() {
        assertFalse(DEFAULT_QUIET_HOURS.copy(enabled = false).cover(Instant.parse("2026-12-31T23:00:00Z")))
    }
}
