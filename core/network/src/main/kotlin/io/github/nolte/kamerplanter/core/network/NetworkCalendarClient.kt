package io.github.nolte.kamerplanter.core.network

import io.github.nolte.kamerplanter.core.connection.ConnectionStore
import io.github.nolte.kamerplanter.core.connection.CredentialStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [CalendarClient] over HTTP.
 *
 * A hand-declared route rather than the generated one: one entry this build cannot read must
 * cost itself and not the month (R-COMPAT-3).
 */
@Singleton
class NetworkCalendarClient @Inject constructor(
    private val apis: InstanceApiFactory,
    private val connections: ConnectionStore,
    private val credentials: CredentialStore,
) : CalendarClient {

    override suspend fun loadMonth(month: YearMonth): CalendarOutcome = runCatchingCancellable {
        val connection = connections.connection.first()
            ?: return CalendarOutcome.Unavailable("the app is not connected to an instance")
        val credential = credentials.load()
        val response = apis.create(connection.baseUrl) { credential }
            .create(RawCalendarApi::class.java)
            .events(
                tenantSlug = connection.tenantSlug,
                // The instance cuts the window in UTC, the phone its days in its own zone. No
                // zone is further off than a day.
                start = month.atDay(1).minusDays(1),
                end = month.atEndOfMonth().plusDays(1),
            )
        val entries = (response.body() as? JsonObject)?.get("events") as? JsonArray
        when {
            response.code() in CREDENTIAL_REFUSED && response.isFromInstance() -> CalendarOutcome.Unauthorized
            !response.isSuccessful || entries == null -> CalendarOutcome.Unavailable(
                "the instance answered HTTP ${response.code()}",
            )
            else -> CalendarOutcome.Loaded(entries.mapNotNull { it.asCalendarEntry() })
        }
    }.getOrElse { CalendarOutcome.Unavailable(it::class.simpleName.orEmpty()) }

    private interface RawCalendarApi {

        @GET("api/v1/t/{tenant_slug}/calendar/events")
        suspend fun events(
            @Path("tenant_slug") tenantSlug: String,
            @Query("start") start: LocalDate,
            @Query("end") end: LocalDate,
        ): Response<JsonElement>
    }
}

/** An entry, or `null` where it has no readable start: there is no day it could stand on. */
private fun JsonElement.asCalendarEntry(): CalendarEntry? {
    val fields = this as? JsonObject ?: return null
    val start = fields.text("start")?.asInstant() ?: return null
    val metadata = fields["metadata"] as? JsonObject
    val names = (metadata?.get("plant_names") as? JsonArray).orEmpty()
        .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    return CalendarEntry(
        id = fields.text("id").orEmpty(),
        title = fields.text("title").orEmpty(),
        description = fields.text("description").orEmpty(),
        category = fields.text("category") ?: CATEGORY_CUSTOM,
        start = start,
        end = fields.text("end")?.asInstant(),
        isAllDay = fields.text("all_day").toBoolean(),
        plantKey = fields.text("plant_key"),
        plantNames = names.ifEmpty { listOfNotNull(metadata?.text("plant_name")) },
    )
}

/** The text of a field, or `null` where it is missing, null or blank. */
private fun JsonObject.text(name: String): String? =
    (this[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

/** Without an offset it is UTC, which is how the instance itself reads it. */
private fun String.asInstant(): Instant? =
    runCatching { OffsetDateTime.parse(this).toInstant() }
        .recoverCatching { LocalDateTime.parse(this).toInstant(ZoneOffset.UTC) }
        .getOrNull()
