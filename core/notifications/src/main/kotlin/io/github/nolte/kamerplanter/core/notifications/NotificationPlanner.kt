package io.github.nolte.kamerplanter.core.notifications

import io.github.nolte.kamerplanter.core.network.DueCare
import io.github.nolte.kamerplanter.core.network.InboxEntry
import io.github.nolte.kamerplanter.core.network.OpenCare
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Everything about the moment of a check that is not on the instance. */
data class Situation(
    /** Names the connected instance and tenant (see [Memory.instance]). */
    val instance: String,
    val now: Instant,
    /** Where the user is; decides when a frost night is over. */
    val zone: ZoneId,
    /** Nothing new may appear now; it is held back and not forgotten. */
    val isQuiet: Boolean = false,
    /** The user is looking at the "Today" view, which lists due care itself. */
    val isCareInView: Boolean = false,
    /** The user's role permits confirming and postponing care. */
    val canAnswer: Boolean = true,
)

/** What a check leads to. */
data class Plan(
    val show: List<Message>,
    /** Tags of notifications whose occasion is over. */
    val remove: Set<String>,
    /** Care became due that is announced by refreshing the "Today" view instead. */
    val refreshCareInView: Boolean,
    val memory: Memory,
)

/**
 * Decides what a check shows and takes back.
 *
 * Pure: what the instance said, what was announced before and the moment go in. The instance
 * decides what is due (R2); this decides only whether and when to say so.
 *
 * [memory] is `null` when notifications were just switched on. What is already in the inbox
 * then counts as known, except what is still to fall due (R6).
 */
fun planNotifications(
    inbox: List<InboxEntry>,
    openCare: List<OpenCare>,
    dueCare: List<DueCare>,
    memory: Memory?,
    situation: Situation,
): Plan {
    val today = Today(
        utc = situation.now.dayIn(ZoneOffset.UTC),
        local = situation.now.dayIn(situation.zone),
    )
    val occasions = inbox.toOccasions(CareDays(openCare, dueCare), today, situation.canAnswer)
    val known = memory?.takeIf { it.instance == situation.instance }
        ?: return Plan(
            show = emptyList(),
            remove = memory?.occasions?.values.orEmpty().map { it.tag }.toSet(),
            refreshCareInView = false,
            memory = Memory(
                instance = situation.instance,
                occasions = occasions.filter { it.standing == Standing.OPEN }
                    .associate { it.message.occasion to Announced(it.message.tag, it.level) },
            ),
        )

    val news = occasions.filter { it.isNews(known.occasions[it.message.occasion], today.utc) }
    val (inView, elsewhere) = news.partition { situation.isCareInView && it.message.isCare }
    val shown = if (situation.isQuiet) emptyList() else elsewhere

    // Whatever is over is forgotten: should it be opened again, that is news.
    val stillThere = occasions.filter { it.standing == Standing.OPEN }.mapTo(mutableSetOf()) { it.message.occasion }
    val announced = known.occasions.filterKeys { it in stillThere } +
        (inView + shown).associate { it.message.occasion to Announced(it.message.tag, it.level) }
    val current = occasions
        .filter { it.standing == Standing.OPEN }
        .filter { announced[it.message.occasion]?.postponedUntil == null }
        .filter { it.message.occasion in announced }
        .mapTo(mutableSetOf()) { it.message.tag }
    return Plan(
        show = shown.map { it.message },
        remove = known.occasions.values.map { it.tag }.toSet() - current,
        refreshCareInView = inView.isNotEmpty(),
        memory = known.copy(occasions = announced),
    )
}

/** Whether the user has not been told yet: never, of a lower level only, or asked to be told again. */
private fun Occasion.isNews(before: Announced?, today: LocalDate): Boolean = when {
    standing != Standing.OPEN -> false
    before == null -> true
    before.postponedUntil != null -> today >= before.postponedUntil
    else -> level > before.level
}

private fun Instant.dayIn(zone: ZoneId): LocalDate = atZone(zone).toLocalDate()
