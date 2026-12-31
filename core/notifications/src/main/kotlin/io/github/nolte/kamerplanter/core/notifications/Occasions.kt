package io.github.nolte.kamerplanter.core.notifications

import io.github.nolte.kamerplanter.core.network.DueCare
import io.github.nolte.kamerplanter.core.network.InboxEntry
import io.github.nolte.kamerplanter.core.network.URGENCY_DUE_TODAY
import io.github.nolte.kamerplanter.core.network.URGENCY_OVERDUE
import java.time.LocalDate

/** Where an occasion stands on the day of the check. */
internal enum class Standing {
    /** Its day is still to come. */
    WAITING,
    OPEN,

    /** Done, postponed, read, or past. */
    CLOSED,
}

/** Something the instance has to say, reduced to one per occasion. */
internal data class Occasion(val message: Message, val level: Int, val standing: Standing)

/** The two calendars a check needs: the instance decides by the UTC day, the user lives in a zone. */
internal data class Today(val utc: LocalDate, val local: LocalDate)

/**
 * Turns the inbox into occasions.
 *
 * Several entries can be about the same care, and an entry can be about care that is long
 * done, so an entry is evidence of an occasion and not the occasion itself.
 */
internal fun List<InboxEntry>.toOccasions(
    dueCare: List<DueCare>,
    today: Today,
    canAnswer: Boolean,
): List<Occasion> {
    val (care, others) = filter { it.type != TYPE_DAILY_SUMMARY }
        .partition { it.type.startsWith(CARE_PREFIX) && it.plantKey != null }
    val dashboard = dueCare.associateBy { it.plantKey to it.action.kind }
    return care.groupBy { it.plantKey to it.careKind }
        .map { (about, entries) -> entries.toCareOccasion(dashboard[about], today, canAnswer) } +
        others.map { it.toOccasion(today) }.distinctBy { it.message.occasion }
}

private fun List<InboxEntry>.toCareOccasion(
    reminder: DueCare?,
    today: Today,
    canAnswer: Boolean,
): Occasion {
    val day = currentDay(reminder, today)
    val current = filter { it.dueDate == day }
    // The reminder rather than an "overdue" entry raised from it: it is the one the instance
    // follows, so it is the one an answer belongs to.
    val entry = current.firstOrNull { !it.isEscalation } ?: current.first()
    val level = current.maxOf { it.escalationLevel }
    // A raised level is news again although the reminder below it was read.
    val news = current.filter { it.isEscalation && it.escalationLevel == level }.ifEmpty { current }
    val isRead = news.any { it.isReadSince(day) }
    val isOpen = when {
        // Entries can outlive the care they announce, so the dashboard decides. It has no line
        // for care without a kind, which leaves the entry's own word.
        entry.careKind != null -> reminder?.action?.urgency in DUE
        else -> current.none { it.isActedOn }
    }
    val tag = "care:${entry.plantKey}:${entry.careKind.orEmpty()}"
    return Occasion(
        message = Message(
            tag = tag,
            occasion = "$tag:$day",
            kind = if (level > 0) MessageKind.OVERDUE_WATERING else MessageKind.CARE,
            entryKey = entry.key,
            title = entry.title.ifBlank { reminder?.plantName.orEmpty() },
            body = entry.body,
            plantKey = entry.plantKey,
            careKind = entry.careKind,
            taskKey = entry.taskKey,
            day = day,
            canAnswer = canAnswer && entry.careKind != null,
        ),
        level = level,
        standing = standing(day, today, isOpen && !isRead),
    )
}

/**
 * The due day the entries of one care are currently about.
 *
 * They can disagree: an entry left over from the last time keeps its old day beside the one
 * that has moved on. The dashboard's day settles it where an entry names it, then the latest
 * day that has come, then the next one.
 */
private fun List<InboxEntry>.currentDay(reminder: DueCare?, today: Today): LocalDate? {
    val days = mapNotNull { it.dueDate }
    val onDashboard = reminder?.action?.dueDate
    return days.firstOrNull { it.toString() == onDashboard?.take(ISO_DATE_LENGTH) }
        ?: days.filter { it <= today.utc }.maxOrNull()
        ?: days.minOrNull()
}

private fun InboxEntry.toOccasion(today: Today): Occasion {
    val frostNight = frostDate
    val unanswered = !isActedOn && !isReadSince(dueDate)
    val message = Message(
        tag = "message:$key",
        occasion = "message:$key",
        kind = MessageKind.GENERAL,
        entryKey = key,
        title = title,
        body = body,
        plantKey = plantKey,
        taskKey = taskKey,
    )
    return when {
        type == TYPE_TASK_DUE && taskKey != null -> Occasion(
            message = message.copy(
                tag = "$type:$taskKey",
                occasion = "$type:$taskKey:$dueDate",
                kind = MessageKind.TASK_DUE,
                day = dueDate,
            ),
            level = 0,
            standing = standing(dueDate, today, unanswered),
        )
        type == TYPE_TASK_ASSIGNED && taskKey != null -> Occasion(
            message = message.copy(
                tag = "$type:$taskKey",
                occasion = "$type:$taskKey",
                kind = MessageKind.TASK_ASSIGNED,
            ),
            level = 0,
            standing = standing(null, today, unanswered),
        )
        type in FROST_TYPES && frostNight != null -> Occasion(
            message = message.copy(
                tag = "frost:${siteKey.orEmpty()}:$frostNight",
                occasion = "frost:${siteKey.orEmpty()}:$frostNight",
                kind = MessageKind.FROST,
                day = frostNight,
                minTemperature = minTemperature,
            ),
            level = 0,
            // Which side of the date the night lies on is not said, so it is over with the date.
            standing = standing(null, today, unanswered && frostNight >= today.local),
        )
        else -> Occasion(message, level = 0, standing = standing(null, today, unanswered))
    }
}

private fun standing(day: LocalDate?, today: Today, isOpen: Boolean): Standing = when {
    day != null && day > today.utc -> Standing.WAITING
    isOpen -> Standing.OPEN
    else -> Standing.CLOSED
}

/** Read on [day] or later. Having read about it before says nothing about the day itself. */
private fun InboxEntry.isReadSince(day: LocalDate?): Boolean =
    readOn?.let { day == null || it >= day } ?: false

private val DUE = setOf(URGENCY_OVERDUE, URGENCY_DUE_TODAY)

private const val CARE_PREFIX = "care."
private const val TYPE_TASK_DUE = "task.due"
private const val TYPE_TASK_ASSIGNED = "task.assigned"

/** Repeats care that is already announced one by one. */
private const val TYPE_DAILY_SUMMARY = "system.daily_summary"

/** The first is what the instance sends; its source reserves the second. */
private val FROST_TYPES = setOf("frost_forecast_warning", "weather.frost")

private const val ISO_DATE_LENGTH = 10
