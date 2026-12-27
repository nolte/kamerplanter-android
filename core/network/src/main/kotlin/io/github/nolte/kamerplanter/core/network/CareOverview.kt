package io.github.nolte.kamerplanter.core.network

/**
 * One open care reminder together with the plant it belongs to.
 *
 * The plant list attaches a reminder to a row it already has, and a plant's page knows which
 * plant it is showing, so [CareAction] alone served both. A view across all plants has neither
 * to lean on: the name has to travel with the reminder.
 */
data class DueCare(
    /** Addresses the plant in every later call, and opens its page; not shown. */
    val plantKey: String,
    /**
     * The dashboard's `plant_name`, or `null` where it is missing or blank.
     *
     * Nullable rather than defaulted to the key: the plant list falls back to an
     * `instance_id`, which this endpoint does not carry, and a raw database key on screen
     * would be worse than the screen saying it has no name for this one.
     */
    val plantName: String?,
    /**
     * The dashboard's own `species_name`.
     *
     * Not the label the plant list builds — that one joins common names and a cultivar from
     * a different endpoint — so the same plant can read slightly differently in two tabs.
     */
    val species: String?,
    val action: CareAction,
)

/**
 * The `urgency` the instance reports for a reminder due on the day it is asked.
 *
 * Named beside [URGENCY_OVERDUE] because a view that groups reminders has to tell the two
 * apart. Anything that is neither stays what [URGENCY_OVERDUE] already says it is: scheduled.
 */
const val URGENCY_DUE_TODAY: String = "due_today"

/** The outcome of reading the tenant's open reminders, in terms a screen can act on. */
sealed interface CareOverviewOutcome {

    /** Every open reminder, in the order the instance listed them. */
    data class Loaded(val reminders: List<DueCare>) : CareOverviewOutcome

    /** The stored credential was refused — the connection needs re-establishing. */
    data object Unauthorized : CareOverviewOutcome

    /** Anything else: unreachable instance, server error, malformed answer. */
    data class Unavailable(val reason: String) : CareOverviewOutcome
}

/**
 * Reads what care is open across the whole tenant.
 *
 * Separate from [PlantsClient], which reads the same dashboard as enrichment: there a failure
 * costs a badge and the list still renders, here the dashboard *is* the answer and its
 * failure has to be reported as one.
 */
interface CareOverviewClient {

    /**
     * Every open care reminder of every plant, unfiltered and in the instance's order.
     *
     * The instance decides what is open and how urgent it is; nothing is derived from dates
     * here, and nothing is re-sorted.
     */
    suspend fun loadDueCare(): CareOverviewOutcome
}
