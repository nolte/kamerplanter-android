package io.github.nolte.kamerplanter.feature.plants

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import io.github.nolte.kamerplanter.core.network.PhaseTarget

/**
 * The phases of the instance's own catalogue.
 *
 * A garden can define phases of its own, so this is wording and not a vocabulary: a name that
 * is not in here is shown as the instance wrote it.
 */
private val PHASE_NAMES: Map<String, Int> = mapOf(
    "germination" to R.string.phase_name_germination,
    "seedling" to R.string.phase_name_seedling,
    "vegetative" to R.string.phase_name_vegetative,
    "flowering" to R.string.phase_name_flowering,
    "bolting" to R.string.phase_name_bolting,
    "flushing" to R.string.phase_name_flushing,
    "dormancy" to R.string.phase_name_dormancy,
    "ripening" to R.string.phase_name_ripening,
    "harvest" to R.string.phase_name_harvest,
    "juvenile" to R.string.phase_name_juvenile,
    "climbing" to R.string.phase_name_climbing,
    "mature" to R.string.phase_name_mature,
    "establishment" to R.string.phase_name_establishment,
    "pup_establishment" to R.string.phase_name_pup_establishment,
    "pre_bloom" to R.string.phase_name_pre_bloom,
    "senescence" to R.string.phase_name_senescence,
    "recovery" to R.string.phase_name_recovery,
    "sprouting" to R.string.phase_name_sprouting,
    "hardening_off" to R.string.phase_name_hardening_off,
    "budding" to R.string.phase_name_budding,
    "corm_ripening" to R.string.phase_name_corm_ripening,
    "tuber_formation" to R.string.phase_name_tuber_formation,
    "drying" to R.string.phase_name_drying,
    "curing" to R.string.phase_name_curing,
    "cloning" to R.string.phase_name_cloning,
    "fruiting" to R.string.phase_name_fruiting,
    "active_growth" to R.string.phase_name_active_growth,
    "maintenance" to R.string.phase_name_maintenance,
    "winter_rest" to R.string.phase_name_winter_rest,
    "summer_rest" to R.string.phase_name_summer_rest,
    "winter_hull_change" to R.string.phase_name_winter_hull_change,
    "short_day_induction" to R.string.phase_name_short_day_induction,
    "bract_coloring" to R.string.phase_name_bract_coloring,
    "young_palm" to R.string.phase_name_young_palm,
    "shaft_growth" to R.string.phase_name_shaft_growth,
    "leaf_phase" to R.string.phase_name_leaf_phase,
    "rest_phase" to R.string.phase_name_rest_phase,
    "sprout_formation" to R.string.phase_name_sprout_formation,
    "dry_storage" to R.string.phase_name_dry_storage,
)

@StringRes
internal fun phaseNameRes(name: String): Int? = PHASE_NAMES[name]

/** A phase by the name the history and the plant carry, which is all they carry. */
@Composable
internal fun phaseLabel(name: String): String = phaseNameRes(name)?.let { stringResource(it) } ?: name

/** A phase on offer, which also brings the catalogue's wording for one this app cannot name. */
@Composable
internal fun phaseLabel(target: PhaseTarget): String {
    phaseNameRes(target.name)?.let { return stringResource(it) }
    val isGerman = LocalConfiguration.current.locales[0].language == "de"
    return target.displayNameDe.takeIf { isGerman } ?: target.displayName ?: target.name
}

/**
 * The reason kept with a phase: the instance's own word for it, or what somebody wrote.
 *
 * The instance overwrites it when the phase is left, so it says how a running phase began and
 * how a past one ended. The wording has to be true of both.
 */
@Composable
internal fun phaseReasonLabel(reason: String): String = when {
    reason == REASON_MANUAL -> stringResource(R.string.plants_phase_reason_manual)
    reason == REASON_CORRECTION -> stringResource(R.string.plants_phase_reason_correction)
    reason == REASON_RUN -> stringResource(R.string.plants_phase_reason_run)
    reason == REASON_DETACHED -> stringResource(R.string.plants_phase_reason_detached)
    reason == REASON_PUP -> stringResource(R.string.plants_phase_reason_pup)
    reason.startsWith(REASON_INITIAL_PREFIX) -> stringResource(R.string.plants_phase_reason_initial)
    reason.startsWith(REASON_AUTO_PREFIX) -> stringResource(R.string.plants_phase_reason_auto)
    else -> reason
}

/** What the web interface sends where nobody gives a reason. */
internal const val REASON_MANUAL = "manual"
internal const val REASON_CORRECTION = "correction"
private const val REASON_RUN = "run_transition"
private const val REASON_DETACHED = "detach_from_run"
private const val REASON_PUP = "clonal_pup"
private const val REASON_INITIAL_PREFIX = "initial"
private const val REASON_AUTO_PREFIX = "auto_"
