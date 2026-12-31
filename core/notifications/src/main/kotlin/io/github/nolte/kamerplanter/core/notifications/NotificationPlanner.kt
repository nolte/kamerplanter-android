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
    /** The tags of what is on the phone now. */
    val onScreen: Set<String> = emptySet(),
    /** The day of the first check that was tried, for the first one that succeeds. */
    val firstTry: LocalDate? = null,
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
 * then counts as known, except what falls due after that day (R6).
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
        ?: Memory(
            instance = situation.instance,
            occasions = occasions.filter { it.standing == Standing.OPEN }
                .filterNot { (it.message.day ?: LocalDate.MIN) > (situation.firstTry ?: LocalDate.MAX) }
                .associate { it.message.occasion to Announced(it.message.tag, it.level) },
        )

    val news = occasions.filter { it.isNews(known.occasions[it.message.occasion], today.utc) }
    val (inView, elsewhere) = news.partition { situation.isCareInView && it.message.isCare }
    // What is about to be taken away makes room.
    val staying = situation.onScreen intersect
        occasions.filter { it.standing == Standing.OPEN }.map { it.message.tag }.toSet()
    val shown = if (situation.isQuiet) emptyList() else elsewhere.fitting(staying)

    // Whatever is over is forgotten: should it be opened again, that is news.
    val stillThere = occasions.filter { it.standing == Standing.OPEN }.mapTo(mutableSetOf()) { it.message.occasion }
    val announced = known.occasions.filterKeys { it in stillThere } +
        (inView + shown).associate { it.message.occasion to Announced(it.message.tag, it.level) }
    val current = occasions
        // What another instance left goes, even if both should use the same key.
        .filter { memory?.instance == situation.instance }
        .filter { it.standing == Standing.OPEN }
        .filter { announced[it.message.occasion]?.postponedUntil == null }
        .filter { it.message.occasion in announced }
        .mapTo(mutableSetOf()) { it.message.tag }
    return Plan(
        show = shown.map { it.message.copy(instance = situation.instance) },
        // What is on the phone without being remembered was left by a check that Android ended,
        // or belongs to an instance connected before.
        remove = (memory?.occasions?.values.orEmpty().map { it.tag } + situation.onScreen).toSet() - current,
        refreshCareInView = inView.isNotEmpty(),
        memory = known.copy(occasions = announced),
    )
}

/**
 * As many as Android accepts beside those already there; the rest follows with a later check.
 *
 * It drops what is beyond its limit without a word. Frost cannot wait, so some places are kept
 * for it.
 */
private fun List<Occasion>.fitting(onScreen: Set<String>): List<Occasion> {
    val (replacing, additional) = partition { it.message.tag in onScreen }
    val (frost, others) = additional.partition { it.message.kind == MessageKind.FROST }
    val shownFrost = frost.take((MAX_ON_SCREEN - onScreen.size).coerceAtLeast(0))
    val keptForFrost = maxOf(KEPT_FOR_FROST, shownFrost.size)
    val shownOthers = others.take((MAX_ON_SCREEN - keptForFrost - onScreen.size).coerceAtLeast(0))
    return filter { it in replacing || it in shownFrost || it in shownOthers }
}

/** Android keeps at most 25 notifications of one app; one of them is the group's summary. */
internal const val MAX_ON_SCREEN = 24

internal const val KEPT_FOR_FROST = 4

/** Whether the user has not been told yet: never, of a lower level only, or asked to be told again. */
private fun Occasion.isNews(before: Announced?, today: LocalDate): Boolean = when {
    standing != Standing.OPEN -> false
    before == null -> true
    before.postponedUntil != null -> today >= before.postponedUntil
    else -> level > before.level
}

private fun Instant.dayIn(zone: ZoneId): LocalDate = atZone(zone).toLocalDate()
