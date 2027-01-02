package io.github.nolte.kamerplanter.feature.plants

import androidx.annotation.StringRes
import io.github.nolte.kamerplanter.core.network.PhaseChangeOutcome
import io.github.nolte.kamerplanter.core.network.PlantPhase
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** What is being done to one entry of the phase history. */
sealed interface PhaseHistoryTask {

    val entry: PlantPhase

    /** In the reader's time zone, which is where a phase begins for them. */
    data class Edit(
        override val entry: PlantPhase,
        val startedAt: ZonedDateTime? = entry.startedAt?.asLocalTime(),
        /** `null` for the running phase: it has no end, and giving it one is a phase change. */
        val endedAt: ZonedDateTime? = entry.endedAt?.asLocalTime(),
    ) : PhaseHistoryTask {
        val newStart: ZonedDateTime? get() = startedAt?.takeIf { it != entry.startedAt?.asLocalTime() }
        val newEnd: ZonedDateTime? get() = endedAt?.takeIf { it != entry.endedAt?.asLocalTime() }
    }

    /** [isOnly]: no other phase is left for the plant to go back to. */
    data class Delete(override val entry: PlantPhase, val isOnly: Boolean) : PhaseHistoryTask
}

data class PhaseHistoryState(
    val task: PhaseHistoryTask? = null,
    val isSaving: Boolean = false,
    /** Why the last attempt did not go through; never [PhaseChangeOutcome.Done]. */
    val refusal: PhaseChangeOutcome? = null,
    /** What went through and has not been announced yet. */
    @param:StringRes val done: Int? = null,
) {
    /** The entry is, or may be, no longer the one that was opened. */
    val isOutdated: Boolean
        get() = refusal is PhaseChangeOutcome.Conflict || refusal == PhaseChangeOutcome.Unanswered

    val canConfirm: Boolean
        get() = !isSaving && !isOutdated && when (task) {
            null -> false
            is PhaseHistoryTask.Edit -> task.newStart != null || task.newEnd != null
            is PhaseHistoryTask.Delete -> true
        }
}

/** What a row of the history offers; the reader's role decides whether there are any. */
internal data class PhaseRowActions(
    val onEdit: (PlantPhase) -> Unit,
    /** `null` where the role does not reach that far. */
    val onDelete: ((PhaseHistoryTask.Delete) -> Unit)?,
)

private fun String.asLocalTime(): ZonedDateTime? =
    runCatching { OffsetDateTime.parse(this).atZoneSameInstant(ZoneId.systemDefault()) }.getOrNull()
