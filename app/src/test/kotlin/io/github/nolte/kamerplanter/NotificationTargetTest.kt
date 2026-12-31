package io.github.nolte.kamerplanter

import io.github.nolte.kamerplanter.core.notifications.Message
import io.github.nolte.kamerplanter.core.notifications.MessageKind
import io.github.nolte.kamerplanter.core.notifications.fromJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

/** Where a tap on a notification leads (F-17). */
class NotificationTargetTest {

    private fun message(kind: MessageKind, plantKey: String?) =
        Message("t", "o", kind, "n1", "50 % + a/b?", "body", plantKey = plantKey)

    @Test
    fun `care opens its plant`() {
        assertEquals("plants/p1", message(MessageKind.CARE, "p1").route())
        assertEquals("plants/p1", message(MessageKind.OVERDUE_WATERING, "p1").route())
    }

    @Test
    fun `everything else opens itself, also where it concerns a plant`() {
        val task = message(MessageKind.TASK_DUE, "p1")
        val argument = task.route().removePrefix("message/")

        assertTrue(task.route().startsWith("message/"))
        assertFalse("nothing in it may end the segment: $argument", argument.any { it in "/?+# " })
        assertEquals(task, Message.fromJson(URLDecoder.decode(argument, "UTF-8")))
    }

    @Test
    fun `a key cannot name another destination`() {
        assertEquals("plants/..%2Fsettings%3Fa", message(MessageKind.CARE, "../settings?a").route())
    }
}
