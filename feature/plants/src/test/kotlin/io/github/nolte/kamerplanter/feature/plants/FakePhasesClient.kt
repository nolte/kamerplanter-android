package io.github.nolte.kamerplanter.feature.plants

import io.github.nolte.kamerplanter.core.network.PhaseChangeOutcome
import io.github.nolte.kamerplanter.core.network.PhaseTargets
import io.github.nolte.kamerplanter.core.network.PlantPhasesClient
import io.github.nolte.kamerplanter.core.network.SectionOutcome
import kotlinx.coroutines.CompletableDeferred
import java.time.Instant

/** Answers with what a test sets, and records what was asked. */
internal class FakePhasesClient : PlantPhasesClient {

    var targets: SectionOutcome<PhaseTargets> =
        SectionOutcome.Loaded(PhaseTargets())
    var outcome: PhaseChangeOutcome = PhaseChangeOutcome.Done
    var gate: CompletableDeferred<Unit>? = null
    val asked = mutableListOf<String>()

    override suspend fun targets(plantKey: String): SectionOutcome<PhaseTargets> = targets

    override suspend fun change(
        plantKey: String,
        targetKey: String,
        reason: String,
        isCorrection: Boolean,
    ): PhaseChangeOutcome {
        asked += "$plantKey, $targetKey, $reason, $isCorrection"
        gate?.await()
        return outcome
    }

    override suspend fun updateDates(
        plantKey: String,
        entryKey: String,
        startedAt: Instant?,
        endedAt: Instant?,
    ): PhaseChangeOutcome {
        asked += "dates $entryKey, $startedAt, $endedAt"
        gate?.await()
        return outcome
    }

    override suspend fun deleteEntry(plantKey: String, entryKey: String): PhaseChangeOutcome {
        asked += "delete $entryKey"
        gate?.await()
        return outcome
    }
}
