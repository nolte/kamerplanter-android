package io.github.nolte.kamerplanter.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * The body of a phase change.
 *
 * No default values: this app's `Json` omits a property that equals its default, and the
 * instance should be told `force` rather than left to assume it (see [NoteRequest]).
 */
@Serializable
internal data class TransitionBody(
    @SerialName("target_phase_key") val targetPhaseKey: String,
    val reason: String,
    val force: Boolean,
)

/** A date that is `null` is left out of the request, and left alone by the instance. */
@Serializable
internal data class PhaseDatesBody(
    @SerialName("entered_at") val enteredAt: String? = null,
    @SerialName("exited_at") val exitedAt: String? = null,
)

/**
 * The phase routes, written by hand for the one thing the generated `PhasesApi` cannot send.
 *
 * None of them carries a tenant in its path, and the instance only looks for the plant in the
 * tenant it is told about: without `X-Active-Tenant` that is the user's personal one, and every
 * plant of a shared garden answers 404. The vendored schema predates the header, so the
 * generated call has no parameter for it.
 *
 * Answers are raw JSON, like the diary's: the fields newer instances add are not in the
 * vendored schema either.
 */
internal interface RawPhasesApi {

    /** [includeUndone] also lists what a planting run took back; older instances ignore it. */
    @GET("api/v1/plant-instances/{plant_key}/phases/history")
    suspend fun history(
        @Header("X-Active-Tenant") tenantSlug: String,
        @Path("plant_key") plantKey: String,
        @Query("include_undone") includeUndone: Boolean = true,
    ): Response<JsonArray>

    @GET("api/v1/plant-instances/{plant_key}/phases/current")
    suspend fun current(
        @Header("X-Active-Tenant") tenantSlug: String,
        @Path("plant_key") plantKey: String,
    ): Response<JsonObject>

    @POST("api/v1/plant-instances/{plant_key}/phases/transition")
    suspend fun transition(
        @Header("X-Active-Tenant") tenantSlug: String,
        @Path("plant_key") plantKey: String,
        @Body body: TransitionBody,
    ): Response<JsonElement>

    @PATCH("api/v1/plant-instances/{plant_key}/phases/history/{history_key}")
    suspend fun updateDates(
        @Header("X-Active-Tenant") tenantSlug: String,
        @Path("plant_key") plantKey: String,
        @Path("history_key") entryKey: String,
        @Body body: PhaseDatesBody,
    ): Response<JsonElement>

    @DELETE("api/v1/plant-instances/{plant_key}/phases/history/{history_key}")
    suspend fun deleteEntry(
        @Header("X-Active-Tenant") tenantSlug: String,
        @Path("plant_key") plantKey: String,
        @Path("history_key") entryKey: String,
    ): Response<Unit>

    /** The plant, for its species and the phase it stands in right now. */
    @GET("api/v1/t/{tenant_slug}/plant-instances/{key}")
    suspend fun plant(
        @Path("tenant_slug") tenantSlug: String,
        @Path("key") plantKey: String,
    ): Response<JsonObject>

    @GET("api/v1/species/{species_key}")
    suspend fun species(
        @Header("X-Active-Tenant") tenantSlug: String,
        @Path("species_key") speciesKey: String,
    ): Response<JsonObject>

    /** Answers a JSON `null` for a species without a sequence, hence the element. */
    @GET("api/v1/species/{species_key}/phase-sequence")
    suspend fun sequence(
        @Header("X-Active-Tenant") tenantSlug: String,
        @Path("species_key") speciesKey: String,
    ): Response<JsonElement>

    @GET("api/v1/species/{species_key}/lifecycle")
    suspend fun lifecycle(
        @Header("X-Active-Tenant") tenantSlug: String,
        @Path("species_key") speciesKey: String,
    ): Response<JsonObject>

    @GET("api/v1/growth-phases")
    suspend fun growthPhases(
        @Header("X-Active-Tenant") tenantSlug: String,
        @Query("lifecycle_key") lifecycleKey: String,
    ): Response<JsonArray>
}
