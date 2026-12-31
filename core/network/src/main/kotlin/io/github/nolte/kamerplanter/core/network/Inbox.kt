package io.github.nolte.kamerplanter.core.network

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * One entry of the instance's notification inbox, as far as this app reads it (R-11).
 *
 * The instance reuses entries: a plant's care entry keeps its [key] while [taskKey] and
 * [dueDate] move on to the next occurrence. [key] therefore addresses an entry and never says
 * whether its occasion was seen before.
 *
 * Every day here is a UTC day, because that is the calendar the instance decides by.
 */
data class InboxEntry(
    /** Addresses the entry when it is answered. */
    val key: String,
    /** The instance's `notification_type`, open-ended: `care.watering`, `task.due`, … */
    val type: String,
    val title: String,
    val body: String,
    /** The plant a care entry is about. */
    val plantKey: String? = null,
    /** The kind of care, in the dashboard's vocabulary. */
    val careKind: String? = null,
    val taskKey: String? = null,
    val siteKey: String? = null,
    /** The day the care or the task falls due; `null` where the entry names none. */
    val dueDate: LocalDate? = null,
    /** The date a frost warning names. Whether the night before or after it is meant is not said. */
    val frostDate: LocalDate? = null,
    val minTemperature: Double? = null,
    /** How often an overdue watering has been raised; 0 for everything else. */
    val escalationLevel: Int = 0,
    /** The entry announces a raised level of another entry rather than an occasion of its own. */
    val isEscalation: Boolean = false,
    /** The day it was read. Read is not done: an open task stays open after its entry was read. */
    val readOn: LocalDate? = null,
    val isActedOn: Boolean = false,
    /**
     * This is the plant's own entry for this care, which the instance keeps up to date and
     * closes when the care is done. Any other care entry is written once, in the morning, and
     * stays unread however the care ends.
     */
    val followsCare: Boolean = false,
)

/** A care task the instance holds open; at most one for a plant and a kind of care. */
data class OpenCare(
    val taskKey: String,
    val plantKey: String,
    /** The kind of care, in the dashboard's vocabulary. */
    val careKind: String,
    val dueDate: LocalDate,
)

/** The hours in which the user wants nothing new to appear, as stored on the instance. */
data class QuietHours(
    val enabled: Boolean,
    val start: LocalTime,
    val end: LocalTime,
    val zone: ZoneId,
)

/** The outcome of reading the inbox. */
sealed interface InboxOutcome {

    data class Loaded(val entries: List<InboxEntry>) : InboxOutcome

    /** The stored credential was refused — asking again changes nothing until it is replaced. */
    data object Unauthorized : InboxOutcome

    /** No usable answer this time; a later attempt may get one. */
    data class Unavailable(
        val reason: String,
        /** Nothing answered at all, as opposed to an instance that answered with an error. */
        val isUnreachable: Boolean = false,
    ) : InboxOutcome
}

/**
 * The instance's notification inbox for the connected tenant.
 *
 * Nothing here marks an entry as read. That is a decision (R15, R29 of
 * `android-notifications`): swiping or tapping on the phone leaves the inbox as it was.
 */
interface InboxClient {

    /** Every entry, read ones included: an open task whose entry was read is still open. */
    suspend fun loadInbox(): InboxOutcome

    /** The care tasks that are open, whenever they are due, or `null` when they cannot be read. */
    suspend fun loadOpenCare(): List<OpenCare>?

    /** The user's quiet hours, or `null` when they cannot be read right now. */
    suspend fun loadQuietHours(): QuietHours?

    /**
     * Records the care an entry announces as done.
     *
     * [taskKey] makes a newer instance recognise a repetition. An older one ignores it and may
     * record the care twice, so a call that failed must not be repeated without the user.
     */
    suspend fun confirmCare(entryKey: String, taskKey: String?): ActionOutcome

    /** Postpones one kind of care for one plant. The entry itself stays as it is. */
    suspend fun snoozeCare(plantKey: String, kind: String, days: Int): ActionOutcome
}
