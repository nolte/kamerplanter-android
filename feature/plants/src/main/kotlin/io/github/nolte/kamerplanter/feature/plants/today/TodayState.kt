package io.github.nolte.kamerplanter.feature.plants.today

import io.github.nolte.kamerplanter.core.network.DueCare
import io.github.nolte.kamerplanter.core.network.URGENCY_DUE_TODAY
import io.github.nolte.kamerplanter.core.network.URGENCY_OVERDUE

/**
 * What the Today tab can be showing.
 *
 * The same distinct states the plant list has, for the same reason: "there is no instance to
 * ask", "nothing is due" and "asking failed" each need something different from the user, and
 * a list-plus-flags model makes them look alike.
 */
sealed interface TodayState {

    /** Before the first answer, and while a failed load is being retried. */
    data object Loading : TodayState

    /** No instance is connected. Nothing is fetched or shown. */
    data object NotConnected : TodayState

    /**
     * The instance answered, and no care reminder is open.
     *
     * [refreshing] for the reason [Content] has it: this state can be pulled to refresh, and
     * the gesture has to show that something is happening.
     */
    data class NothingDue(val refreshing: Boolean = false) : TodayState

    /**
     * The open reminders, grouped.
     *
     * [refreshing] is true while a reload the user pulled for runs behind the list. Reloads
     * the app starts by itself — on every showing of the tab — keep the list up and say
     * nothing.
     */
    data class Content(
        val sections: List<TodaySection>,
        val refreshing: Boolean = false,
    ) : TodayState

    /**
     * The load failed. [credentialRejected] separates the one failure a retry cannot fix,
     * exactly as on the plant list: the way out is Settings, not "try again".
     */
    data class Failed(val credentialRejected: Boolean) : TodayState
}

/** One group of reminders; never empty — a group with nothing in it is not listed. */
data class TodaySection(val urgency: Urgency, val reminders: List<DueCare>)

/**
 * The three groups the view shows, in the order it shows them.
 *
 * Read off the `urgency` string the instance assigns, never off a date: what counts as late
 * is the instance's judgement, made with a schedule this app cannot see.
 */
enum class Urgency {
    OVERDUE,
    DUE_TODAY,

    /**
     * Scheduled, and also where an urgency this build has never heard of lands. The app
     * already reads every value other than "overdue" as calm; a new value arriving as an
     * alarm, or as a missing entry, would both be worse.
     */
    UPCOMING,
}

/**
 * Groups reminders by the instance's urgency, keeping its order within each group.
 *
 * `groupBy` preserves encounter order, which is the whole of "in the instance's order" —
 * nothing here sorts.
 */
internal fun List<DueCare>.intoSections(): List<TodaySection> {
    val grouped = groupBy { reminder ->
        when (reminder.action.urgency) {
            URGENCY_OVERDUE -> Urgency.OVERDUE
            URGENCY_DUE_TODAY -> Urgency.DUE_TODAY
            else -> Urgency.UPCOMING
        }
    }
    return Urgency.entries.mapNotNull { urgency ->
        grouped[urgency]?.let { TodaySection(urgency, it) }
    }
}
