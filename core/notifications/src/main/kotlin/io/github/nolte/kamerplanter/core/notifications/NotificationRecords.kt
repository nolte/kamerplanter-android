package io.github.nolte.kamerplanter.core.notifications

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import io.github.nolte.kamerplanter.core.connection.Connection
import io.github.nolte.kamerplanter.core.network.QuietHours
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Everything this module keeps between two checks. */
@Serializable
data class NotificationRecord(
    /** The user's switch. */
    val isOn: Boolean = false,
    /** The instance refused the credential; nothing is asked until the user connects again. */
    val isRefused: Boolean = false,
    /** The last check got no answer at all. */
    val isUnreachable: Boolean = false,
    val lastCheckMillis: Long? = null,
    /** The last quiet hours the instance named, for a check that cannot read them. */
    val quietHours: KnownQuietHours? = null,
    /**
     * The instance and tenant all of this is about, and `null` once the user has disconnected.
     * Named here while there is no connection, the instance ended the sign-in by itself.
     */
    val instance: String? = null,
    /** When the first check was tried. What fell due since then is news (R6), however late it is. */
    val firstTryMillis: Long? = null,
    /** `null` until the first check after switching on or changing the instance. */
    val memory: Memory? = null,
    /**
     * Counts what the user did: switching, connecting, disconnecting. A check that began
     * before such a step must not write its result after it.
     */
    val generation: Int = 0,
    /** The hint in "Today" has served its purpose: dismissed, or notifications were switched on. */
    val isHintDone: Boolean = false,
) {
    val isActive: Boolean get() = isOn && !isRefused

    /** The same switch, with nothing known about any instance. */
    fun forgotten() = NotificationRecord(isOn = isOn, generation = generation + 1, isHintDone = isHintDone)
}

/** [QuietHours] as they are stored. */
@Serializable
data class KnownQuietHours(val enabled: Boolean, val start: String, val end: String, val zone: String) {

    constructor(hours: QuietHours) : this(
        enabled = hours.enabled,
        start = hours.start.toString(),
        end = hours.end.toString(),
        zone = hours.zone.id,
    )

    fun toQuietHours() = QuietHours(enabled, LocalTime.parse(start), LocalTime.parse(end), ZoneId.of(zone))
}

/** The one place the [NotificationRecord] is read and changed. */
@Singleton
class NotificationRecords @Inject constructor(private val store: DataStore<NotificationRecord>) {

    val record: Flow<NotificationRecord> = store.data

    /**
     * Held while notifications are shown or taken away together with what is remembered about
     * them. Without it, a check that is just finishing could post for an instance the user has
     * left, right after its notifications were removed.
     */
    val publishing = Mutex()

    suspend fun current(): NotificationRecord = store.data.first()

    suspend fun update(change: (NotificationRecord) -> NotificationRecord) {
        store.updateData(change)
    }
}

/** Names the instance and tenant a [Memory] belongs to. */
internal val Connection.instance: String get() = "$baseUrl $tenantSlug"

internal object NotificationRecordSerializer : Serializer<NotificationRecord> {

    /** Lenient towards a record written by a newer build. */
    private val json = Json { ignoreUnknownKeys = true }

    override val defaultValue = NotificationRecord()

    override suspend fun readFrom(input: InputStream): NotificationRecord = try {
        json.decodeFromString(input.readBytes().decodeToString())
    } catch (unreadable: SerializationException) {
        throw CorruptionException("the notification record could not be read", unreadable)
    }

    override suspend fun writeTo(t: NotificationRecord, output: OutputStream) {
        output.write(json.encodeToString(t).encodeToByteArray())
    }
}
