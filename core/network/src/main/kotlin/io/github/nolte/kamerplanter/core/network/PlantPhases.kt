package io.github.nolte.kamerplanter.core.network

import java.time.Instant

/** What a plant's page shows about its phases: where it stands, and how it got there. */
data class PlantPhases(
    /** `null` where the instance has nothing to say about it, or could not. */
    val current: CurrentPhase? = null,
    /** Newest first, the running phase included. */
    val history: List<PlantPhase> = emptyList(),
)

/** What the instance works out about the running phase. */
data class CurrentPhase(
    val name: String?,
    val daysInPhase: Int?,
    /** The instance's own phase name; `null` at the end of the path. */
    val nextPhase: String?,
    /** ISO date; absent on instances that do not forecast it. */
    val expectedHarvestOn: String?,
    /** The plant stands in a phase whose harvest has opened. */
    val isHarvestOpen: Boolean,
)

/** One phase a plant can be moved to. */
data class PhaseTarget(
    val key: String,
    val name: String,
    /** The catalogue's own wording, for a phase this app has no name for. */
    val displayName: String?,
    val displayNameDe: String?,
    val typicalDays: Int?,
)

/**
 * The phases on offer for one plant.
 *
 * Offered, not permitted: whether a change is in order is decided by the instance when it is
 * asked for, and its refusal carries the reason.
 */
data class PhaseTargets(
    /** In the order the species runs through them, without the phase the plant stands in. */
    val path: List<PhaseTarget> = emptyList(),
    /** The way out of the path, where the species declares it for the running phase. */
    val prematureBolting: PhaseTarget? = null,
    /** The plant has left the path; no further change leads anywhere. */
    val isOffPath: Boolean = false,
)

/** How a write to a plant's phases came out. */
sealed interface PhaseChangeOutcome {

    data object Done : PhaseChangeOutcome

    data object Unauthorized : PhaseChangeOutcome

    /** A role, not a connection: no re-pairing widens it. */
    data object NotPermitted : PhaseChangeOutcome

    /**
     * An active planting run owns the plant's phase.
     *
     * [runUrl] is the run's page in the instance's web UI, which is served under the address
     * the app talks to; `null` where the instance did not name the run.
     */
    data class RunOwned(val runUrl: String?) : PhaseChangeOutcome

    /** Somebody else changed it first; what the page shows is no longer the state. */
    data class Conflict(val reason: String) : PhaseChangeOutcome

    /** No answer came back, so the change may or may not have been made. */
    data object Unanswered : PhaseChangeOutcome

    data class Failed(val reason: String) : PhaseChangeOutcome
}

/** Moves a plant through its phases, and keeps the record of it right. */
interface PlantPhasesClient {

    /** What the plant can be moved to, from its species' phase sequence. */
    suspend fun targets(plantKey: String): SectionOutcome<PhaseTargets>

    /**
     * Moves the plant to [targetKey].
     *
     * [isCorrection] lifts the order of the phases, for a plant recorded in the wrong one.
     * Never repeated on its own: a change that arrived twice is refused the second time.
     */
    suspend fun change(
        plantKey: String,
        targetKey: String,
        reason: String,
        isCorrection: Boolean,
    ): PhaseChangeOutcome

    /** Puts an entry's dates right; `null` leaves that date as it is. */
    suspend fun updateDates(
        plantKey: String,
        entryKey: String,
        startedAt: Instant?,
        endedAt: Instant?,
    ): PhaseChangeOutcome

    /** Removes an entry. Removing the running one puts the plant back into the one before. */
    suspend fun deleteEntry(plantKey: String, entryKey: String): PhaseChangeOutcome
}
