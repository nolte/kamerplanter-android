package io.github.nolte.kamerplanter

import io.github.nolte.kamerplanter.core.notifications.Message
import io.github.nolte.kamerplanter.core.notifications.toJson
import java.net.URLEncoder

internal const val MESSAGE_ARG = "message"

/** One message on its own. It travels in the route, so it is still there after process death. */
internal const val MESSAGE_ROUTE = "message/{$MESSAGE_ARG}"

/**
 * Where a tap on a notification leads: care to its plant (R19), anything else to itself (R20).
 *
 * Encoded, because the activity can be started by other apps, and a key with a slash in it
 * would otherwise name a different destination or none.
 */
internal fun Message.route(): String {
    val plant = plantKey
    return if (isCare && plant != null) "plants/${plant.encoded()}" else "message/${toJson().encoded()}"
}

/** `URLEncoder` writes a space as `+`, which the navigation library reads as a plus. */
private fun String.encoded(): String = URLEncoder.encode(this, Charsets.UTF_8.name()).replace("+", "%20")
