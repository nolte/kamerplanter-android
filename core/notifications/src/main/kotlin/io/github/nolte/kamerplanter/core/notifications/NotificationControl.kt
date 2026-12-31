package io.github.nolte.kamerplanter.core.notifications

import io.github.nolte.kamerplanter.core.connection.ConnectionStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** What the settings show about notifications. */
data class NotificationStatus(
    val isOn: Boolean,
    /** The instance ended the sign-in, so nothing is checked until the user connects again. */
    val isRefused: Boolean,
    /** The last check got no answer at all. */
    val isUnreachable: Boolean,
    val lastCheckMillis: Long?,
)

/** Switches notifications, and keeps the hourly check in step with the switch and the connection. */
@Singleton
class NotificationControl @Inject constructor(
    private val records: NotificationRecords,
    private val connections: ConnectionStore,
    private val schedule: CheckSchedule,
    private val publisher: NotificationPublisher,
) {

    val status: Flow<NotificationStatus> =
        combine(records.record, connections.connection) { record, connection ->
            NotificationStatus(
                isOn = record.isOn,
                isRefused = record.isRefused || record.isOn && record.instance != null && connection == null,
                isUnreachable = record.isUnreachable,
                lastCheckMillis = record.lastCheckMillis,
            )
        }

    /** Whether "Today" should still point out that notifications exist (R5). */
    val isHintDue: Flow<Boolean> = records.record.map { !it.isHintDone && !it.isOn }.distinctUntilChanged()

    suspend fun dismissHint() = records.update { it.copy(isHintDone = true) }

    /** The user moved the switch. Either way nothing before this moment counts any more (R6). */
    suspend fun switch(on: Boolean) {
        val connected = connections.connection.first()?.instance
        records.update {
            // Moved either way, the user has found the switch.
            if (it.isOn == on) it else it.forgotten().copy(isOn = on, instance = connected, isHintDone = true)
        }
    }

    /**
     * The user connected an instance, possibly the same one again.
     *
     * Has to be told rather than observed: connecting again with the same details leaves the
     * stored connection equal to the one before.
     */
    suspend fun onConnected() = records.update {
        it.copy(isRefused = false, isUnreachable = false, generation = it.generation + 1)
    }

    /** The user is about to disconnect. The switch stays, and applies to the next instance. */
    suspend fun onDisconnecting() = records.update { it.forgotten() }

    /**
     * The connection is gone. Forgets once more what [keepInStep] may have noted between the
     * two calls, or it would take this for a sign-in the instance ended.
     */
    suspend fun onDisconnected() = records.publishing.withLock {
        records.update { it.forgotten() }
        publisher.removeAll()
    }

    /** Follows the switch and the connection for as long as the app's process lives. */
    suspend fun keepInStep() {
        combine(records.record, connections.connection) { record, connection ->
            Target(record.isOn, record.isActive, connection?.instance)
        }.distinctUntilChanged().collect(::apply)
    }

    private suspend fun apply(target: Target) {
        val isReplaced = records.publishing.withLock {
            val known = records.current().instance
            // Asked again: the target may have waited here while the connection changed.
            val instance = connections.connection.first()?.instance
            val isReplaced = instance != null && known != null && known != instance
            // A sign-in the instance ended leaves the notifications: the care is still open, and
            // connecting again to the same instance would not announce it a second time.
            val isDisconnected = instance == null && known == null
            if (!target.isOn || isDisconnected || isReplaced) publisher.removeAll()
            if (isReplaced) records.update { it.forgotten() }
            if (instance != null) records.update { it.copy(instance = instance) }
            isReplaced
        }
        if (target.isActive && target.instance != null) {
            publisher.prepare()
            schedule.start(afresh = isReplaced)
        } else {
            schedule.stop()
        }
    }

    private data class Target(val isOn: Boolean, val isActive: Boolean, val instance: String?)
}
