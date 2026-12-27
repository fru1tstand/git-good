package me.fru1t.gitgood.engine.calibration

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSetInput
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.EffectiveLoad
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.ReactiveScaling
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.model.XpEconomyConfig

/** Pre-validated working set paired with its resolved SI anchor, RIR, and calibration blocks. */
internal data class ResolvedCalibrationSet(
  val input: CalibrationSetInput,
  val anchorSi: Double,
  val effectiveBlocks: Double,
  val effectiveRir: Double,
  val fatigueMultiplier: Double,
)

/**
 * Resolves the canonical calibration anchor in SI (`perSideEffectiveLoadSi` for `MASS_KG`,
 * `rawAnchor` for non-`MASS_KG` profiles such as `P04` PSI and `P06`–`P10` cardio).
 */
internal fun resolveCalibrationAnchorSi(
  set: CommitSet,
  unitClass: AnchorUnitClass,
): Double = when (unitClass) {
  AnchorUnitClass.MASS_KG -> {
    if (set.perSideEffectiveLoadSi > 0.0) {
      set.perSideEffectiveLoadSi
    } else {
      EffectiveLoad.computePerSide(set.effectiveLoadSi, set.stationSnapshot.loadMode)
    }
  }
  else -> max(0.0, set.rawAnchor)
}

/**
 * Returns the calibration-effective reactive count for [set], using `min(L, R)` for
 * unilateral split sets (`PRD.md` §2.3 Set Tag Matrix) and `rawReactive` otherwise.
 */
internal fun effectiveReactiveForCalibration(set: CommitSet): Int =
  if (set.isUnilateralSplit && set.actualReactiveLeft != null && set.actualReactiveRight != null) {
    minOf(set.actualReactiveLeft!!, set.actualReactiveRight!!)
  } else {
    set.rawReactive
  }

/**
 * Infers per-working-set RIRs in execution order (`XP_ECONOMY.md` §7 #4, `PRD.md` §2.4):
 * - Warmups are excluded.
 * - Any set with `[F]` (`attributes.failure`) or `<= 0` effective reps overrides to `0.0 RIR`.
 * - When [explicitRirFeedback] is present, assigns `explicitRirFeedback.rirValue` to the final
 *   non-failure working set `n` and steps earlier sets `i < n` up by `+0.5 RIR/set` capped at `5.0`.
 * - When unrated, falls back to `config.fallbackRir` (`2.0`).
 */
internal fun inferWorkingSetRirs(
  sets: List<CommitSet>,
  explicitRirFeedback: RirFeedback?,
  config: XpEconomyConfig,
): Map<String, Double> {
  val workingSets = sets
    .filter { it.attributes.isWorkingSet }
    .sortedBy { it.sequenceIndex }
  if (workingSets.isEmpty()) return emptyMap()

  val isFailureOrZero = workingSets.map { set ->
    set.attributes.failure || effectiveReactiveForCalibration(set) <= 0
  }

  val anchorNonFailureIndex = if (explicitRirFeedback != null) {
    isFailureOrZero.indexOfLast { failed -> !failed }
  } else {
    -1
  }

  val result = LinkedHashMap<String, Double>(workingSets.size)
  for (index in workingSets.indices) {
    val set = workingSets[index]
    val rir = when {
      isFailureOrZero[index] -> 0.0
      explicitRirFeedback != null && anchorNonFailureIndex >= 0 -> {
        val distanceFromAnchor = (anchorNonFailureIndex - index).coerceAtLeast(0)
        min(
          config.rirBackInferenceCap,
          explicitRirFeedback.rirValue + config.rirBackInferenceStep * distanceFromAnchor,
        )
      }
      else -> config.fallbackRir
    }
    result[set.id] = rir
  }
  return result
}

/**
 * Resolves RIRs for all sets in a `(exerciseId, pinnedTupleKey)` group, preferring any explicit
 * per-set `inferredRir` passed in [CalibrationSetInput] while falling back to [inferWorkingSetRirs]
 * (and always enforcing `0.0 RIR` on `[F]` or `0`-rep attempts).
 */
internal fun resolveGroupSetRirs(
  groupInputs: List<CalibrationSetInput>,
  config: XpEconomyConfig,
): Map<String, Double> {
  val explicitFeedback = groupInputs
    .asSequence()
    .mapNotNull { it.explicitRir }
    .lastOrNull()
  val backInferred = inferWorkingSetRirs(
    sets = groupInputs.map { it.set },
    explicitRirFeedback = explicitFeedback,
    config = config,
  )
  val resolved = LinkedHashMap<String, Double>(groupInputs.size)
  for (input in groupInputs) {
    val reps = effectiveReactiveForCalibration(input.set)
    val rir = when {
      input.set.attributes.failure || reps <= 0 -> 0.0
      input.inferredRir != null -> input.inferredRir!!.coerceIn(0.0, config.rirBackInferenceCap)
      else -> backInferred[input.set.id] ?: config.fallbackRir
    }
    resolved[input.set.id] = rir
  }
  return resolved
}

/**
 * Estimates observed power-law exponent `k_e` via log-log OLS when at least two distinct
 * power-law reactive block counts exist (`REPS`, `P02` 10s blocks, `P03` 10m blocks), returning
 * `null` otherwise or for profiles that bypass the rep power-law curve (`P05`–`P10`).
 */
internal fun estimateObservedKe(
  positiveSets: List<ResolvedCalibrationSet>,
): Double? {
  val powerLawSets = positiveSets.filter {
    !ReactiveScaling.bypassesRepPowerLaw(it.input.version.measurementProfile)
  }
  val distinctBlocks = powerLawSets.map { it.effectiveBlocks }.distinct()
  if (distinctBlocks.size < 2) return null

  val points = powerLawSets.mapNotNull { item ->
    val rEff = item.effectiveBlocks + item.effectiveRir
    val deFatiguedLoad = item.anchorSi / item.fatigueMultiplier
    if (rEff <= 0.0 || deFatiguedLoad <= 0.0) {
      null
    } else {
      ln(rEff) to ln(deFatiguedLoad)
    }
  }
  if (points.size < 2) return null

  val meanX = points.sumOf { it.first } / points.size
  val meanY = points.sumOf { it.second } / points.size
  var sumDx2 = 0.0
  var sumDxDy = 0.0
  for ((x, y) in points) {
    val dx = x - meanX
    val dy = y - meanY
    sumDx2 += dx * dx
    sumDxDy += dx * dy
  }
  if (sumDx2 <= CalibrationConstants.REGRESSION_VARIANCE_EPSILON) return null

  val rawKe = -(sumDxDy / sumDx2)
  return rawKe.coerceIn(CalibrationConstants.MIN_KE, CalibrationConstants.MAX_KE)
}

/**
 * Reconstructs implied fresh `A_{1,e}` from positive working sets (`1..maxEffectiveReps` blocks,
 * or non-power-law cardio/cycle sessions), applying `WorkoutSentiment` (`0.25x` calibration weight)
 * and any `0`-rep upper-bound caps.
 */
internal fun computeSessionImpliedA1(
  positiveSets: List<ResolvedCalibrationSet>,
  zeroRepCapLoadsSi: List<Double>,
  ke: Double,
  priorA1: Double?,
  sentiment: WorkoutSentiment?,
  config: XpEconomyConfig,
): Double? {
  val minZeroRepCap = zeroRepCapLoadsSi.filter { it > 0.0 }.minOrNull()

  if (positiveSets.isEmpty()) {
    if (minZeroRepCap == null) return null
    return if (priorA1 != null) min(priorA1, minZeroRepCap) else minZeroRepCap
  }

  val topSetImpliedA1 = positiveSets.maxOf { item ->
    val profile = item.input.version.measurementProfile
    if (ReactiveScaling.bypassesRepPowerLaw(profile)) {
      item.anchorSi / item.fatigueMultiplier
    } else {
      val rEff = (item.effectiveBlocks + item.effectiveRir).coerceAtLeast(1.0)
      (item.anchorSi * rEff.pow(ke)) / item.fatigueMultiplier
    }
  }
  val sentimentAdjusted = applySentimentModulation(topSetImpliedA1, sentiment, config)
  return if (minZeroRepCap != null) {
    min(sentimentAdjusted, minZeroRepCap)
  } else {
    sentimentAdjusted
  }
}

/**
 * Applies light 5-tier [WorkoutSentiment] modulation scaled by `config.sentimentCalibrationWeight`
 * (`0.25x`, centered at `NEUTRAL = 3` where multiplier is `1.0`).
 */
internal fun applySentimentModulation(
  impliedA1: Double,
  sentiment: WorkoutSentiment?,
  config: XpEconomyConfig,
): Double {
  if (sentiment == null) return impliedA1
  val centeredTier = sentiment.tier - WorkoutSentiment.NEUTRAL.tier
  val multiplier = 1.0 +
    CalibrationConstants.SENTIMENT_MODULATION_SLOPE * centeredTier * config.sentimentCalibrationWeight
  return impliedA1 * multiplier
}

/** Clamps [candidate] within `[baseline * (1 - maxFraction), baseline * (1 + maxFraction)]`. */
internal fun clampRelativeChange(
  candidate: Double,
  baseline: Double,
  maxFraction: Double,
): Double {
  val lower = baseline * (1.0 - maxFraction)
  val upper = baseline * (1.0 + maxFraction)
  return candidate.coerceIn(lower, upper)
}

/** Resolves primary muscles credited by an exercise version (falling back to highest weight). */
internal fun resolvePrimaryMuscles(input: CalibrationSetInput): Set<MajorMuscleGroup> {
  val ratios = input.version.majorSubregionRatios
  val primary = ratios.primaryMuscles()
  if (primary.isNotEmpty()) return primary
  val topMuscle = ratios.majorWeights.maxByOrNull { it.value }?.key
  return if (topMuscle != null) setOf(topMuscle) else emptySet()
}
