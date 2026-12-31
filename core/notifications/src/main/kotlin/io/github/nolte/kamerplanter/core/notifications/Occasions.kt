package io.github.nolte.kamerplanter.core.notifications

import io.github.nolte.kamerplanter.core.network.DueCare
import io.github.nolte.kamerplanter.core.network.InboxEntry
import io.github.nolte.kamerplanter.core.network.OpenCare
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
 * The day each care falls due, as the instance has it.
 *
 * An open task decides. The dashboard speaks only for care without one: up to `v0.6.1` it
 * reckons with the plain interval where the task follows the growth phase, and in every version
 * it leaves out kinds that can have a task.
 */
internal class CareDays(openCare: List<OpenCare>, dueCare: List<DueCare>) {

    private val tasks = openCare.associateBy { it.plantKey to it.careKind }
    private val dashboard = dueCare.associateBy { it.plantKey to it.action.kind }

    fun dueDay(plantKey: String?, careKind: String?): LocalDate? =
        tasks[plantKey to careKind]?.dueDate ?: dashboard[plantKey to careKind]?.action?.dueDate?.asDay()

    fun taskKey(plantKey: String?, careKind: String?): String? = tasks[plantKey to careKind]?.taskKey

    fun plantName(plantKey: String?, careKind: String?): String? = dashboard[plantKey to careKind]?.plantName

    private fun String.asDay(): LocalDate? = runCatching { LocalDate.parse(take(ISO_DATE_LENGTH)) }.getOrNull()
}

/**
 * Turns the inbox into occasions.
 *
 * Several entries can be about the same care, and an entry can be about care that is long
 * done, so an entry is evidence of an occasion and not the occasion itself.
 */
internal fun List<InboxEntry>.toOccasions(
    careDays: CareDays,
    today: Today,
    canAnswer: Boolean,
): List<Occasion> {
    val (care, others) = filter { it.type != TYPE_DAILY_SUMMARY }
        // Without a kind it cannot be told whether the care is still open, nor be answered.
        .partition { it.type.startsWith(CARE_PREFIX) && it.plantKey != null && it.careKind != null }
    return care.groupBy { it.plantKey to it.careKind }
        .mapNotNull { (_, entries) -> entries.toCareOccasion(careDays, today, canAnswer) } +
        others.filterNot { it.repeatsOneOf(others) }.map { it.toOccasion(today) }.distinctBy { it.message.occasion }
}

/** A care task of no known kind has a morning entry beside its task entry, which never closes. */
private fun InboxEntry.repeatsOneOf(others: List<InboxEntry>): Boolean =
    type.startsWith(CARE_PREFIX) && taskKey != null && others.any { it.type == TYPE_TASK_DUE && it.taskKey == taskKey }

/** The care these entries are about, or `null` where none of them speaks of the current due day. */
private fun List<InboxEntry>.toCareOccasion(careDays: CareDays, today: Today, canAnswer: Boolean): Occasion? {
    val about = first()
    val day = careDays.dueDay(about.plantKey, about.careKind)
    val openTask = careDays.taskKey(about.plantKey, about.careKind)
    val current = filter { it.isAbout(day, openTask) }
    if (day == null || current.isEmpty()) return null
    // The plant's own entry first, never an "overdue" one raised from it: it is the one the
    // instance follows, so it is the one an answer belongs to.
    val entry = current.minBy { if (it.isEscalation) 2 else if (it.followsCare) 0 else 1 }
    val level = current.maxOf { it.escalationLevel }
    // A raised level is news again although the reminder below it was read.
    val news = current.filter { it.isEscalation && it.escalationLevel == level }.ifEmpty { current }
    val tag = "care:${entry.plantKey}:${entry.careKind}"
    return Occasion(
        message = Message(
            tag = tag,
            occasion = "$tag:$day",
            // A postponed watering keeps its level and is not overdue on its new day.
            kind = if (level > 0 && day < today.utc) MessageKind.OVERDUE_WATERING else MessageKind.CARE,
            entryKey = entry.key,
            // The dashboard first: the entry falls back to a database key for a nameless plant.
            title = careDays.plantName(entry.plantKey, entry.careKind) ?: entry.title,
            body = entry.body,
            plantKey = entry.plantKey,
            careKind = entry.careKind,
            taskKey = entry.taskKey,
            day = day,
            canAnswer = canAnswer,
        ),
        level = level,
        standing = standing(day, today, isOpen = news.none { it.isReadSince(day) }),
    )
}

/**
 * Whether an entry speaks of the care due on [day], and not of an earlier one long done.
 *
 * It does where it names the day or the open task. The plant's own entry also does as long as
 * nobody has acted on it. The day alone is not enough: up to `v0.6.1` an entry stays behind when
 * the care is postponed or its task is moved.
 */
private fun InboxEntry.isAbout(day: LocalDate?, openTask: String?): Boolean =
    dueDate == day || (taskKey != null && taskKey == openTask) || (followsCare && !isActedOn)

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

private const val CARE_PREFIX = "care."
private const val TYPE_TASK_DUE = "task.due"
private const val TYPE_TASK_ASSIGNED = "task.assigned"

/** Repeats care that is already announced one by one. */
private const val TYPE_DAILY_SUMMARY = "system.daily_summary"

/** The first is what the instance sends; its source reserves the second. */
private val FROST_TYPES = setOf("frost_forecast_warning", "weather.frost")

private const val ISO_DATE_LENGTH = 10
