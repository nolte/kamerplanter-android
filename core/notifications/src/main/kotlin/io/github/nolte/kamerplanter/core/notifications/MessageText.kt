package io.github.nolte.kamerplanter.core.notifications

import android.content.Context
import java.text.NumberFormat

/** What a [Message] says, in the user's language where the app knows its kind (R10). */
class MessageText(val title: String, val text: String, val detail: String = text)

fun Message.wording(context: Context): MessageText {
    val date = day?.asShortDate(context)
    return when (kind) {
        MessageKind.CARE, MessageKind.OVERDUE_WATERING -> {
            val template = if (kind == MessageKind.CARE) R.string.care_due_on else R.string.care_overdue_since
            MessageText(
                title = title,
                text = listOfNotNull(
                    context.getString(careLabelRes(careKind)),
                    date?.let { context.getString(template, it) },
                ).joinToString(SEPARATOR),
            )
        }
        MessageKind.TASK_DUE -> MessageText(
            title = title,
            text = date?.let { context.getString(R.string.message_task_due_on, it) }
                ?: context.getString(R.string.message_task_due),
        )
        MessageKind.TASK_ASSIGNED -> MessageText(title, context.getString(R.string.message_task_assigned))
        MessageKind.FROST -> {
            val text = listOfNotNull(
                date,
                minTemperature?.let {
                    context.getString(R.string.message_frost_temperature, NumberFormat.getInstance().format(it))
                },
            ).joinToString(SEPARATOR)
            // Which place is meant stands only in the instance's own sentence.
            MessageText(
                title = context.getString(R.string.message_frost),
                text = text,
                detail = listOf(text, body).filter { it.isNotBlank() }.joinToString("\n"),
            )
        }
        MessageKind.GENERAL -> MessageText(title, body)
    }
}

private const val SEPARATOR = " · "
