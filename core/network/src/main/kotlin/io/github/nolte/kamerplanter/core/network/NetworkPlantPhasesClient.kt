package io.github.nolte.kamerplanter.core.network

import android.util.Log
import io.github.nolte.kamerplanter.core.connection.ConnectionStore
import io.github.nolte.kamerplanter.core.connection.CredentialStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import retrofit2.Response
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Reads a plant's possible phases and changes its phase on the connected instance. */
@Singleton
class NetworkPlantPhasesClient @Inject constructor(
    private val apis: InstanceApiFactory,
    private val connections: ConnectionStore,
    private val credentials: CredentialStore,
) : PlantPhasesClient {

    override suspend fun targets(plantKey: String): SectionOutcome<PhaseTargets> =
        runCatchingCancellable {
            val target = target() ?: return SectionOutcome.Unavailable(NOT_CONNECTED)
            SectionOutcome.Loaded(target.readTargets(plantKey))
        }.getOrElse { failure ->
            when {
                failure !is HttpFailure -> SectionOutcome.Unavailable(failure::class.simpleName.orEmpty())
                failure.status in CREDENTIAL_REFUSED -> SectionOutcome.Unauthorized
                failure.status == HTTP_NOT_FOUND -> SectionOutcome.NotFound
                else -> SectionOutcome.Unavailable("the instance answered HTTP ${failure.status}")
            }
        }

    override suspend fun change(
        plantKey: String,
        targetKey: String,
        reason: String,
        isCorrection: Boolean,
    ): PhaseChangeOutcome = write {
        api.transition(tenant, plantKey, TransitionBody(targetKey, reason, isCorrection))
    }

    override suspend fun updateDates(
        plantKey: String,
        entryKey: String,
        startedAt: Instant?,
        endedAt: Instant?,
    ): PhaseChangeOutcome = write(goneIsConflict = true) {
        api.updateDates(tenant, plantKey, entryKey, PhaseDatesBody(startedAt?.toString(), endedAt?.toString()))
    }

    override suspend fun deleteEntry(plantKey: String, entryKey: String): PhaseChangeOutcome =
        write(goneIsConflict = true) { api.deleteEntry(tenant, plantKey, entryKey) }

    /** [goneIsConflict] for an entry of the history: one that is not there any more was removed elsewhere. */
    private suspend fun write(
        goneIsConflict: Boolean = false,
        request: suspend Target.() -> Response<*>,
    ): PhaseChangeOutcome {
        val target = target() ?: return PhaseChangeOutcome.Failed(NOT_CONNECTED)
        return runCatchingCancellable {
            target.request().requireSuccess()
            PhaseChangeOutcome.Done
        }.getOrElse { failure ->
            failure.asOutcome(target.baseUrl).let {
                val isGone = (failure as? HttpFailure)?.status == HTTP_NOT_FOUND
                if (goneIsConflict && isGone && it is PhaseChangeOutcome.Failed) {
                    PhaseChangeOutcome.Conflict(it.reason)
                } else {
                    it
                }
            }
        }
    }

    /**
     * The sequence of the plant's species, or its older growth phases where it has none.
     *
     * Only the instance's own "there is no sequence" leads to the growth phases. A sequence
     * that could not be read says nothing about them, and they may describe a path the plant
     * is not on.
     */
    private suspend fun Target.readTargets(plantKey: String): PhaseTargets {
        val plant = api.plant(tenant, plantKey).bodyOrThrow()
        val standsIn = plant.textOrNull("current_phase_key")
        val speciesKey = plant.textOrNull("species_key") ?: return PhaseTargets()
        val entries = api.sequence(tenant, speciesKey).bodyOrThrow().entries()
        return if (entries.isEmpty()) {
            PhaseTargets(path = growthPhases(speciesKey).filter { it.key != standsIn })
        } else {
            fromSequence(entries, speciesKey, standsIn)
        }
    }

    private suspend fun Target.fromSequence(
        entries: List<Entry>,
        speciesKey: String,
        standsIn: String?,
    ): PhaseTargets {
        val (offPath, path) = entries.partition { it.isOffPath }
        val bolting = offPath.firstOrNull { it.target.name == PHASE_BOLTING && it.target.key != standsIn }
        val standing = entries.firstOrNull { it.target.key == standsIn }
        return PhaseTargets(
            path = path.map { it.target }.filter { it.key != standsIn },
            prematureBolting = bolting?.target
                ?.takeIf { standing != null && boltsFrom(speciesKey, standing.target.name) },
            isOffPath = standing?.isOffPath == true,
        )
    }

    /**
     * Whether the species declares that it can bolt out of [phase].
     *
     * A failure costs this one offer and not the dialogue: the ordinary change is what the
     * reader came for.
     */
    private suspend fun Target.boltsFrom(speciesKey: String, phase: String): Boolean =
        runCatchingCancellable {
            val declared = api.species(tenant, speciesKey).bodyOrThrow()["premature_bolting_from_phases"]
            (declared as? JsonArray).orEmpty().any { (it as? JsonPrimitive)?.content == phase }
        }.getOrDefault(false)

    private suspend fun Target.growthPhases(speciesKey: String): List<PhaseTarget> {
        val lifecycle = api.lifecycle(tenant, speciesKey)
        // A species with neither a sequence nor a lifecycle has no phases, which is an answer.
        val key = lifecycle.takeIf { it.code() != HTTP_NOT_FOUND }?.bodyOrThrow()?.textOrNull("key")
            ?: return emptyList()
        return api.growthPhases(tenant, key).bodyOrThrow()
            .mapNotNull { it as? JsonObject }
            .sortedBy { it.intOrNull("sequence_order") ?: 0 }
            .mapNotNull { it.asTarget(key = it.textOrNull("key"), days = it.intOrNull("typical_duration_days")) }
    }

    private class Entry(val target: PhaseTarget, val isOffPath: Boolean)

    private class Target(val api: RawPhasesApi, val tenant: String, val baseUrl: String)

    private suspend fun target(): Target? {
        val connection = connections.connection.first() ?: return null
        val credential = credentials.load()
        return Target(
            // A change sent again after a lost answer would be refused as "already in phase".
            api = apis.create(connection.baseUrl, resendsAfterLoss = false) { credential }
                .create(RawPhasesApi::class.java),
            tenant = connection.tenantSlug,
            baseUrl = connection.baseUrl,
        )
    }

    private class HttpFailure(val status: Int, val body: String?) : Exception("HTTP $status")

    private companion object {

        const val LOG_TAG = "PlantPhases"
        const val NOT_CONNECTED = "the app is not connected to an instance"
        const val HTTP_NOT_FOUND = 404
        const val HTTP_CONFLICT = 409

        /** The off-path phase a species can bolt into ahead of time. */
        const val PHASE_BOLTING = "bolting"
        const val ERROR_RUN_OWNED = "phase.run_owned"

        /** A 409 that choosing again cannot get past: a stored record no longer fits its model. */
        const val ERROR_DAMAGED_RECORD = "STORED_DOCUMENT_INVALID"

        fun <T> Response<T>.requireSuccess() {
            if (!isSuccessful) throw HttpFailure(code(), errorBody()?.string())
        }

        fun <T> Response<T>.bodyOrThrow(): T {
            requireSuccess()
            return body() ?: throw HttpFailure(code(), null)
        }

        fun Any.entries(): List<Entry> = ((this as? JsonObject)?.get("entries") as? JsonArray)
            .orEmpty()
            .mapNotNull { it as? JsonObject }
            .sortedBy { it.intOrNull("sequence_order") ?: 0 }
            .mapNotNull { entry ->
                val definition = entry["phase_definition"] as? JsonObject ?: return@mapNotNull null
                definition.asTarget(
                    key = entry.textOrNull("key"),
                    days = entry.intOrNull("override_duration_days")
                        ?: definition.intOrNull("typical_duration_days"),
                )?.let { Entry(it, isOffPath = entry.isTrue("is_off_path")) }
            }

        fun JsonObject.asTarget(key: String?, days: Int?): PhaseTarget? = PhaseTarget(
            key = key ?: return null,
            name = textOrNull("name") ?: return null,
            displayName = textOrNull("display_name"),
            displayNameDe = textOrNull("display_name_de"),
            typicalDays = days,
        )

        fun Throwable.asOutcome(baseUrl: String): PhaseChangeOutcome {
            if (this !is HttpFailure) return PhaseChangeOutcome.Unanswered
            val reason = body.instanceErrorDetail() ?: "the instance answered HTTP $status"
            log(status, reason)
            return when {
                status == HTTP_UNAUTHORIZED -> PhaseChangeOutcome.Unauthorized
                status == HTTP_FORBIDDEN -> PhaseChangeOutcome.NotPermitted
                body.instanceErrorCode() == ERROR_RUN_OWNED ->
                    PhaseChangeOutcome.RunOwned(body.owningRun()?.let { runUrl(baseUrl, it) })
                status == HTTP_CONFLICT && body.instanceErrorCode() != ERROR_DAMAGED_RECORD ->
                    PhaseChangeOutcome.Conflict(reason)
                else -> PhaseChangeOutcome.Failed(reason)
            }
        }

        /** Guarded, because a logger that throws would replace the outcome with a crash. */
        fun log(status: Int, reason: String) {
            runCatching { Log.w(LOG_TAG, "the phase change was refused with HTTP $status: $reason") }
        }

        /** `details[0].run_key`; the whole body was parseable, or there would be no code. */
        fun String?.owningRun(): String? =
            ((Json.parseToJsonElement(orEmpty()) as? JsonObject)?.get("details") as? JsonArray)
                .orEmpty()
                .firstNotNullOfOrNull { (it as? JsonObject)?.textOrNull("run_key") }

        fun runUrl(baseUrl: String, runKey: String): String? = baseUrl.withTrailingSlash().toHttpUrlOrNull()
            ?.newBuilder()
            ?.addPathSegments("durchlaeufe/planting-runs")
            ?.addPathSegment(runKey)
            ?.build()
            ?.toString()
    }
}
