package io.github.nolte.kamerplanter.core.network

import kotlinx.serialization.json.JsonArray
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path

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

    @GET("api/v1/plant-instances/{plant_key}/phases/history")
    suspend fun history(
        @Header("X-Active-Tenant") tenantSlug: String,
        @Path("plant_key") plantKey: String,
    ): Response<JsonArray>
}
