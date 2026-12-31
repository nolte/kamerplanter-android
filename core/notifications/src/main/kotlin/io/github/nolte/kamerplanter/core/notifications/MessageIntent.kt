package io.github.nolte.kamerplanter.core.notifications

import android.content.Intent
import android.net.Uri
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** The action of the intent a tap on a notification opens the app with. */
const val ACTION_OPEN_MESSAGE = "io.github.nolte.kamerplanter.OPEN_MESSAGE"

private const val EXTRA_MESSAGE = "message"

private val json = Json { ignoreUnknownKeys = true }

fun Message.toJson(): String = json.encodeToString(this)

/** The message, or `null` for text that is none: it may come from another app or an older build. */
fun Message.Companion.fromJson(text: String): Message? = try {
    json.decodeFromString<Message>(text)
} catch (_: SerializationException) {
    null
} catch (_: IllegalArgumentException) {
    null
} catch (_: java.time.DateTimeException) {
    null
}

/** The message a notification was about, or `null` where the intent carries none. */
fun Intent.message(): Message? = getStringExtra(EXTRA_MESSAGE)?.let(Message::fromJson)

/** The tag goes into the data as well: Android takes intents that differ in extras only for one. */
internal fun Intent.putMessage(message: Message): Intent =
    setData(Uri.fromParts("kamerplanter-message", message.tag, null)).putExtra(EXTRA_MESSAGE, message.toJson())
