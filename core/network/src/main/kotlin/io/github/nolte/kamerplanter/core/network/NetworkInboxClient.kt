package io.github.nolte.kamerplanter.core.network

import io.github.nolte.kamerplanter.core.connection.ConnectionStore
import io.github.nolte.kamerplanter.core.connection.CredentialStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [InboxClient] over HTTP.
 *
 * Hand-declared routes rather than the generated `NotificationsApi`: one entry this build
 * cannot read must cost itself and not the whole inbox (R-COMPAT-3), and the vendored schema
 * does not know `task_key` on the act route yet.
 */
@Singleton
class NetworkInboxClient @Inject constructor(
    private val apis: InstanceApiFactory,
    private val connections: ConnectionStore,
    private val credentials: CredentialStore,
    private val changes: PlantDataChanges,
) : InboxClient {

    override suspend fun loadInbox(): InboxOutcome = runCatchingCancellable {
        val (retrofit, tenant) = target() ?: return InboxOutcome.Unavailable(NOT_CONNECTED)
        val api = retrofit.create(RawInboxApi::class.java)
        val entries = mutableListOf<InboxEntry>()
        // Page by page to the end: the list is sorted by creation and entries are reused, so
        // one that became current today can sit behind months of others. `total` counts the
        // page and not the inbox, which leaves a short page as the only sign of the end.
        for (page in 0 until MAX_PAGES) {
            val response = api.list(tenant, offset = page * PAGE_SIZE, limit = PAGE_SIZE)
            val items = (response.body() as? JsonObject)?.get("items") as? JsonArray
            if (response.code() in CREDENTIAL_REFUSED && response.isFromInstance()) return InboxOutcome.Unauthorized
            if (!response.isSuccessful || items == null) {
                return InboxOutcome.Unavailable("the instance answered HTTP ${response.code()}")
            }
            entries += items.mapNotNull { it.asInboxEntry() }
            if (items.size < PAGE_SIZE) break
        }
        // An entry written between two pages moves the rest down by one and repeats the last.
        InboxOutcome.Loaded(entries.distinctBy { it.key })
    }.getOrElse { InboxOutcome.Unavailable(it::class.simpleName.orEmpty(), isUnreachable = it is IOException) }

    override suspend fun loadOpenCare(): List<OpenCare>? = runCatchingCancellable {
        val (retrofit, tenant) = target() ?: return null
        val api = retrofit.create(RawInboxApi::class.java)
        OPEN_STATUSES.flatMap { status ->
            val tasks = mutableListOf<JsonElement>()
            for (page in 0 until MAX_PAGES) {
                val response = api.careTasks(tenant, status, offset = page * PAGE_SIZE, limit = PAGE_SIZE)
                val items = response.body().takeIf { response.isSuccessful } as? JsonArray ?: return null
                tasks.addAll(items)
                if (items.size < PAGE_SIZE) break
            }
            tasks.mapNotNull { it.asOpenCare() }
        }
    }.getOrNull()

    override suspend fun loadQuietHours(): QuietHours? = runCatchingCancellable {
        val (retrofit, tenant) = target() ?: return null
        val response = retrofit.create(RawInboxApi::class.java).preferences(tenant)
        ((response.body() as? JsonObject)?.get("quiet_hours") as? JsonObject)?.asQuietHours()
    }.getOrNull()

    override suspend fun confirmCare(entryKey: String, taskKey: String?): ActionOutcome =
        answer { tenant -> create(RawInboxApi::class.java).act(tenant, entryKey, ACTION_CONFIRM, taskKey) }

    override suspend fun snoozeCare(plantKey: String, kind: String, days: Int): ActionOutcome =
        answer { tenant -> create(RawInboxApi::class.java).snooze(tenant, plantKey, SnoozeRequest(kind, days)) }

    private suspend fun answer(
        call: suspend Retrofit.(tenant: String) -> Response<JsonElement>,
    ): ActionOutcome = runCatchingCancellable {
        val (retrofit, tenant) = target(resendsAfterLoss = false) ?: return ActionOutcome.Failed(NOT_CONNECTED)
        val response = retrofit.call(tenant)
        when {
            response.isSuccessful -> {
                changes.notifyChanged()
                ActionOutcome.Done
            }
            response.code() == HTTP_UNAUTHORIZED -> ActionOutcome.Unauthorized
            // On a write this is the role, not the credential (see CREDENTIAL_REFUSED).
            response.code() == HTTP_FORBIDDEN -> ActionOutcome.NotPermitted
            else -> ActionOutcome.Failed("the instance answered HTTP ${response.code()}")
        }
    }.getOrElse { ActionOutcome.Failed(it::class.simpleName.orEmpty()) }

    private suspend fun target(resendsAfterLoss: Boolean = true): Pair<Retrofit, String>? {
        val connection = connections.connection.first() ?: return null
        val credential = credentials.load()
        return apis.create(connection.baseUrl, resendsAfterLoss) { credential } to connection.tenantSlug
    }

    private interface RawInboxApi {

        @GET("api/v1/t/{tenant_slug}/notifications")
        suspend fun list(
            @Path("tenant_slug") tenantSlug: String,
            @Query("offset") offset: Int,
            @Query("limit") limit: Int,
        ): Response<JsonElement>

        @GET("api/v1/t/{tenant_slug}/tasks?category=care_reminder")
        suspend fun careTasks(
            @Path("tenant_slug") tenantSlug: String,
            @Query("status") status: String,
            @Query("offset") offset: Int,
            @Query("limit") limit: Int,
        ): Response<JsonElement>

        @GET("api/v1/t/{tenant_slug}/notifications/preferences")
        suspend fun preferences(@Path("tenant_slug") tenantSlug: String): Response<JsonElement>

        @POST("api/v1/t/{tenant_slug}/notifications/{key}/act")
        suspend fun act(
            @Path("tenant_slug") tenantSlug: String,
            @Path("key") key: String,
            @Query("action_id") actionId: String,
            @Query("task_key") taskKey: String?,
        ): Response<JsonElement>

        /** No tenant in the path: without the header the instance looks in the user's personal one. */
        @POST("api/v1/care-reminders/plants/{plant_key}/snooze")
        suspend fun snooze(
            @Header("X-Active-Tenant") tenantSlug: String,
            @Path("plant_key") plantKey: String,
            @Body body: SnoozeRequest,
        ): Response<JsonElement>
    }

    private companion object {

        const val NOT_CONNECTED = "the app is not connected to an instance"

        /** The one action every care entry accepts. */
        const val ACTION_CONFIRM = "confirm"

        /** The statuses in which the instance still waits for a care task; it filters by one at a time. */
        val OPEN_STATUSES = listOf("pending", "in_progress")

        /** The most the instance hands out at once. */
        const val PAGE_SIZE = 200

        /** An end for an instance that never sends a short page. */
        const val MAX_PAGES = 25
    }
}

/** No defaults: a value equal to its default would not be sent (see [NoteRequest]). */
@Serializable
internal data class SnoozeRequest(
    @SerialName("reminder_type") val reminderType: String,
    @SerialName("snooze_days") val snoozeDays: Int,
)

/**
 * Whether this can be the instance's own answer: it always speaks JSON, errors included.
 *
 * A check also runs in a foreign Wi-Fi, where another device may hold the instance's address
 * and refuse a request it does not know. That must not count as the credential being refused.
 */
private fun Response<*>.isFromInstance(): Boolean = headers()["Content-Type"]?.contains("json") == true

/** An entry, or `null` where it lacks what every reader needs: a key and a type. */
private fun JsonElement.asInboxEntry(): InboxEntry? {
    val fields = this as? JsonObject ?: return null
    val key = fields.text("key") ?: return null
    val type = fields.text("notification_type") ?: return null
    val data = fields["data"] as? JsonObject ?: JsonObject(emptyMap())
    return InboxEntry(
        key = key,
        type = type,
        title = fields.text("title").orEmpty(),
        body = fields.text("body").orEmpty(),
        plantKey = data.text("plant_key") ?: data.text("entity_key")
            .takeIf { data.text("entity_type") == ENTITY_PLANT },
        careKind = data.text("reminder_type"),
        taskKey = data.text("task_key"),
        siteKey = data.text("site_key"),
        dueDate = data.text("due_date")?.asUtcDay(),
        frostDate = data.text("expected_date")?.asUtcDay(),
        minTemperature = data.text("min_temp")?.toDoubleOrNull(),
        escalationLevel = fields.text("escalation_level")?.toIntOrNull() ?: 0,
        isEscalation = fields.text("parent_notification_key") != null,
        readOn = fields.text("read_at")?.asUtcDay(),
        isActedOn = fields.text("acted_at") != null,
        followsCare = fields.text("group_key") == "$type:${data.text("plant_key")}",
    )
}

/** An open care task, or `null` where it does not say which care it is or when. */
private fun JsonElement.asOpenCare(): OpenCare? {
    val fields = this as? JsonObject
    val key = fields?.text("key")
    val plantKey = fields?.text("entity_key")
    // Up to v0.6.1 the end of the name is the only place that says it: "Monstera — watering".
    val careKind = fields?.text("reminder_type")
        ?: fields?.text("name")?.substringAfterLast(" — ", missingDelimiterValue = "")?.ifBlank { null }
    val dueDate = fields?.text("due_date")?.asUtcDay()
    val isComplete = key != null && plantKey != null && careKind != null && dueDate != null
    return if (isComplete) OpenCare(key, plantKey, careKind, dueDate) else null
}

private const val ENTITY_PLANT = "plant_instance"

/** Read the way the instance reads them: it checks neither the times nor the zone it stores. */
private fun JsonObject.asQuietHours(): QuietHours? = runCatching {
    QuietHours(
        enabled = text("enabled")?.toBooleanStrictOrNull() ?: true,
        start = requireNotNull(text("start")).asTime(),
        end = requireNotNull(text("end")).asTime(),
        zone = runCatching { ZoneId.of(text("timezone")) }.getOrDefault(INSTANCE_ZONE),
    )
}.getOrNull()

/** `7:00` as well as `07:00`. */
private fun String.asTime(): LocalTime = split(":").let { LocalTime.of(it[0].toInt(), it[1].toInt()) }

private val INSTANCE_ZONE: ZoneId = ZoneId.of("Europe/Berlin")

/** The text of a field, or `null` where it is missing, null or blank. */
private fun JsonObject.text(name: String): String? =
    (this[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

/**
 * The UTC day of a date, a date-time or a date-time with an offset.
 *
 * Without an offset it is UTC, which is how the instance itself reads it.
 */
private fun String.asUtcDay(): LocalDate? =
    runCatching { OffsetDateTime.parse(this).withOffsetSameInstant(ZoneOffset.UTC).toLocalDate() }
        .recoverCatching { LocalDateTime.parse(this).toLocalDate() }
        .recoverCatching { LocalDate.parse(this) }
        .getOrNull()
