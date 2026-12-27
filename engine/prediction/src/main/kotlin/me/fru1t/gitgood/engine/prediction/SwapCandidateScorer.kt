package me.fru1t.gitgood.engine.prediction

import kotlin.math.round
import kotlin.math.sqrt
import me.fru1t.gitgood.core.contracts.workout.CatalogExerciseInput
import me.fru1t.gitgood.core.contracts.workout.SwapCandidate
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.MuscleSubRegion

/**
 * Pure Smart Swap candidate scoring and Tier 0/1/2 target preview (`PRD.md` §3 CUJ 4).
 * Draft mutation lives in `:core:domain` (`ApplySwapUseCase`).
 */
internal class SwapCandidateScorer(
  private val targetPredictor: TargetPredictor,
) {
  fun scoreSwapCandidates(
    sourceExercise: Exercise,
    sourceVersion: ExerciseVersion,
    candidates: List<CatalogExerciseInput>,
    activeInjuredMuscles: Set<MajorMuscleGroup>,
    activeInjuredExercises: Set<String>,
    candidateHistories: Map<String, List<CommitSet>>,
    candidateCalibrations: Map<String, ExerciseCalibration>,
    muscleScales: List<ExerciseMuscleScale>,
    muscleStrengthIndices: List<MuscleStrengthIndex>,
    familiesById: Map<String, ExerciseFamily>,
    effortSlider: Int,
    deloadActive: Boolean,
    bwEffKg: Double?,
  ): List<SwapCandidate> {
    val sourceVector = buildSubregionVector(sourceVersion)
    val sourcePrimaries = sourceVersion.majorSubregionRatios.primaryMuscles()
    val sourceReactive = sourceVersion.measurementProfile.reactiveDimension

    return candidates
      .asSequence()
      .filter { cand ->
        val id = cand.exercise.uuid
        id != sourceExercise.uuid &&
          id !in activeInjuredExercises &&
          cand.activeVersion.majorSubregionRatios.majorWeights.keys.none { it in activeInjuredMuscles }
      }
      .map { cand ->
        val candVector = buildSubregionVector(cand.activeVersion)
        val overlapPct = cosineOverlapPercent(sourceVector, candVector)
        val sameFamily = cand.activeVersion.familyId == sourceVersion.familyId
        val candPrimaries = cand.activeVersion.majorSubregionRatios.primaryMuscles()
        val sharedPrimaries = sourcePrimaries intersect candPrimaries
        val sameSubRegion = sharedPrimaries.any { muscle ->
          dominantSubRegion(sourceVersion, muscle) == dominantSubRegion(cand.activeVersion, muscle)
        }
        val history = candidateHistories[cand.exercise.uuid].orEmpty()
        val calib = candidateCalibrations[cand.exercise.uuid]
        val (goalMin, goalMax) = PredictionMath.defaultReactiveRange(cand.activeVersion.measurementProfile)
        val predictedTarget = targetPredictor.predictSetTargets(
          exercise = cand.exercise,
          activeVersion = cand.activeVersion,
          pinnedTupleKey = "",
          history = history,
          exerciseCalibration = calib,
          muscleScales = muscleScales,
          muscleStrengthIndices = muscleStrengthIndices,
          muscleFreshness = emptyMap(),
          intraSessionFatigue = 1.0,
          effortSlider = effortSlider,
          deloadActive = deloadActive,
          targetReactiveMin = goalMin,
          targetReactiveMax = goalMax,
          stationSnapshot = null,
          bwEffKg = bwEffKg,
        )
        val familyId = cand.activeVersion.familyId
        SwapCandidate(
          exerciseId = cand.exercise.uuid,
          canonicalName = cand.exercise.canonicalName,
          familyId = familyId,
          familyName = familiesById[familyId]?.name.orEmpty(),
          defaultLoadMode = cand.exercise.defaultLoadMode,
          reactiveDimension = cand.activeVersion.measurementProfile.reactiveDimension,
          overlapScorePct = overlapPct,
          sameFamily = sameFamily,
          sameSubRegion = sameSubRegion,
          equipmentType = cand.exercise.equipmentType,
          isHidden = cand.exercise.isHidden,
          predictedTarget = predictedTarget,
          activeInjuryFlag = false,
          activeInjurySwapRecommended = false,
        )
      }
      .sortedWith(
        compareByDescending<SwapCandidate> { it.reactiveDimension == sourceReactive }
          .thenByDescending { it.sameFamily }
          .thenByDescending { it.overlapScorePct }
          .thenByDescending { it.sameSubRegion }
          .thenByDescending { predictionTierPriority(it.predictedTarget.predictionTier) }
          .thenBy { it.canonicalName }
          .thenBy { it.exerciseId },
      )
      .toList()
  }

  private fun predictionTierPriority(tier: Int): Int = when (tier) {
    1 -> 2
    2 -> 1
    else -> 0
  }

  private fun buildSubregionVector(version: ExerciseVersion): Map<MuscleSubRegion, Double> {
    val vector = LinkedHashMap<MuscleSubRegion, Double>()
    for ((muscle, majorWeight) in version.majorSubregionRatios.majorWeights) {
      if (majorWeight <= 0.0) continue
      val subShares = version.majorSubregionRatios.effectiveSubRegionShares(muscle)
      for ((subRegion, share) in subShares) {
        if (share > 0.0) {
          vector[subRegion] = (vector[subRegion] ?: 0.0) + majorWeight * share
        }
      }
    }
    return vector
  }

  private fun cosineOverlapPercent(
    a: Map<MuscleSubRegion, Double>,
    b: Map<MuscleSubRegion, Double>,
  ): Double {
    if (a.isEmpty() || b.isEmpty()) return 0.0
    var dot = 0.0
    var normASq = 0.0
    var normBSq = 0.0
    for ((key, valA) in a) {
      normASq += valA * valA
      val valB = b[key]
      if (valB != null) dot += valA * valB
    }
    for (valB in b.values) {
      normBSq += valB * valB
    }
    val denom = sqrt(normASq) * sqrt(normBSq)
    if (denom <= 0.0) return 0.0
    val pct = (dot / denom) * 100.0
    return (round(pct * 10.0) / 10.0).coerceIn(0.0, 100.0)
  }

  private fun dominantSubRegion(
    version: ExerciseVersion,
    muscle: MajorMuscleGroup,
  ): MuscleSubRegion? =
    version.majorSubregionRatios
      .effectiveSubRegionShares(muscle)
      .entries
      .sortedWith(compareByDescending<Map.Entry<MuscleSubRegion, Double>> { it.value }.thenBy { it.key.ordinal })
      .firstOrNull()
      ?.key
}
