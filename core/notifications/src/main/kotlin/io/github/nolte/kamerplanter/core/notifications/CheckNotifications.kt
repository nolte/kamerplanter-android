package io.github.nolte.kamerplanter.core.notifications

import io.github.nolte.kamerplanter.core.connection.ConnectionStore
import io.github.nolte.kamerplanter.core.connection.TenantRole
import io.github.nolte.kamerplanter.core.network.CareOverviewClient
import io.github.nolte.kamerplanter.core.network.CareOverviewOutcome
import io.github.nolte.kamerplanter.core.network.InboxClient
import io.github.nolte.kamerplanter.core.network.InboxOutcome
import io.github.nolte.kamerplanter.core.network.OpenCare
import io.github.nolte.kamerplanter.core.network.QuietHours
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import javax.inject.Inject

/**
 * One check: asks the instance, and brings the notifications on the phone in line with it.
 *
 * Silent about failure (R25). An instance out of reach is the normal state of a phone away from
 * home; the record says when the last check succeeded, and the next one catches up.
 */
class CheckNotifications @Inject constructor(
    private val inbox: InboxClient,
    private val care: CareOverviewClient,
    private val connections: ConnectionStore,
    private val records: NotificationRecords,
    private val publisher: NotificationPublisher,
    private val clock: Clock,
) {

    /** `false` if the user switched or connected meanwhile, so that the result was dropped. */
    suspend operator fun invoke(): Boolean {
        val before = records.current()
        val connection = connections.connection.first()
        if (!before.isActive || connection == null) return true
        records.updateSince(before) { it.copy(firstTryMillis = it.firstTryMillis ?: clock.millis()) }

        val answer = coroutineScope {
            val entries = async { inbox.loadInbox() }
            val openCare = async { inbox.loadOpenCare() }
            val dueCare = async { care.loadDueCare() }
            val quietHours = async { inbox.loadQuietHours() }
            Answer(entries.await(), openCare.await(), dueCare.await(), quietHours.await())
        }

        // Not cancellable: what is on the screen and what is remembered about it change together.
        return withContext(NonCancellable) {
            records.publishing.withLock {
                val isStillWanted = records.current().generation == before.generation &&
                    connections.connection.first()?.instance == connection.instance
                when {
                    // Before asking whether the connection is still there: a refused session
                    // renewal removes it, and that is a refusal as well.
                    answer.isRefused -> records.updateSince(before) { it.copy(isRefused = true) }
                    isStillWanted ->
                        settle(answer, before, connection.instance, connection.tenantRole != TenantRole.VIEWER)
                }
                isStillWanted || answer.isRefused
            }
        }
    }

    private suspend fun settle(
        answer: Answer,
        before: NotificationRecord,
        instance: String,
        canAnswer: Boolean,
    ) {
        val entries = (answer.inbox as? InboxOutcome.Loaded)?.entries
        val reminders = (answer.care as? CareOverviewOutcome.Loaded)?.reminders
        // Half an answer is none: the tasks and the dashboard decide which care is still open.
        if (entries == null || answer.openCare == null || reminders == null) {
            val isUnreachable = (answer.inbox as? InboxOutcome.Unavailable)?.isUnreachable == true
            records.updateSince(before) { it.copy(isUnreachable = isUnreachable) }
            return
        }
        val record = records.current()
        val quietHours = answer.quietHours ?: record.quietHours?.toQuietHours() ?: DEFAULT_QUIET_HOURS
        val now = clock.instant()
        val plan = planNotifications(
            inbox = entries,
            openCare = answer.openCare,
            dueCare = reminders,
            memory = record.memory,
            situation = Situation(
                instance = instance,
                now = now,
                zone = clock.zone,
                // Blocked by Android is treated like quiet hours: held back, not used up. What
                // is still open appears once the user allows notifications again.
                isQuiet = quietHours.cover(now) || !publisher.canShow(),
                onScreen = publisher.onScreen(),
                firstTry = record.firstTryMillis?.let {
                    Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate()
                },
                canAnswer = canAnswer,
            ),
        )
        // The screen first: ended in between, the next check shows the same again in its place,
        // where the other order would lose it.
        publisher.remove(plan.remove)
        publisher.show(plan.show)
        records.updateSince(before) {
            it.copy(
                isUnreachable = false,
                lastCheckMillis = now.toEpochMilli(),
                quietHours = answer.quietHours?.let(::KnownQuietHours) ?: it.quietHours,
                memory = plan.memory,
            )
        }
    }

    private suspend fun NotificationRecords.updateSince(
        before: NotificationRecord,
        change: (NotificationRecord) -> NotificationRecord,
    ) = update { if (it.generation == before.generation) change(it) else it }

    private class Answer(
        val inbox: InboxOutcome,
        val openCare: List<OpenCare>?,
        val care: CareOverviewOutcome,
        val quietHours: QuietHours?,
    ) {
        /** By the inbox alone: only it can tell the instance's refusal from a stranger's. */
        val isRefused = inbox == InboxOutcome.Unauthorized
    }
}
