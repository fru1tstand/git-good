package me.fru1t.gitgood.engine.calibration

import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.ReferenceContender
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Pure reference-anchor selection (`13-week` rolling window, `+2` session hysteresis,
 * manual override lock) and exact `A_{1,e}` continuity rescaling helpers.
 */
internal object ReferenceAnchorSolver {

  fun selectReferenceAnchor(
    muscleId: MajorMuscleGroup,
    unitClass: AnchorUnitClass,
    currentReferenceExerciseId: String?,
    isManualOverride: Boolean,
    contenders13w: List<ReferenceContender>,
    config: XpEconomyConfig,
  ): ReferenceContender? {
    val matching = contenders13w.filter {
      it.muscleId == muscleId && it.anchorUnitClass == unitClass
    }
    if (matching.isEmpty()) return null

    if (isManualOverride && currentReferenceExerciseId != null) {
      return matching.firstOrNull { it.exerciseId == currentReferenceExerciseId }
    }

    val eligible = matching.filter { it.qualifyingSessionCount > 0 }
    if (eligible.isEmpty()) {
      return currentReferenceExerciseId?.let { refId ->
        matching.firstOrNull { it.exerciseId == refId }
      }
    }

    val best = eligible.sortedWith(
      compareByDescending<ReferenceContender> { it.qualifyingSessionCount }
        .thenByDescending { it.totalWorkingSets }
        .thenByDescending { it.exerciseId == currentReferenceExerciseId }
        .thenBy { it.exerciseId },
    ).first()

    if (currentReferenceExerciseId == null) return best

    val incumbent = matching.firstOrNull { it.exerciseId == currentReferenceExerciseId }
    if (best.exerciseId == currentReferenceExerciseId) return incumbent

    val incumbentSessions = incumbent?.qualifyingSessionCount ?: 0
    return if (best.qualifyingSessionCount >= incumbentSessions + config.referenceHysteresisMargin) {
      best
    } else {
      incumbent
    }
  }

  fun rescaleForReferenceChange(
    muscleId: MajorMuscleGroup,
    unitClass: AnchorUnitClass,
    newReferenceExerciseId: String,
    priorState: CalibrationSnapshot,
    nowUtcMillis: Long,
  ): CalibrationSnapshot {
    val newRefScaleEntry = priorState.muscleScales
      .filter { it.exerciseId == newReferenceExerciseId && it.muscleId == muscleId }
      .sortedWith(compareBy<ExerciseMuscleScale> { it.pinnedTupleKey != "" }.thenBy { it.pinnedTupleKey })
      .firstOrNull()

    val scaleRatio = newRefScaleEntry?.sem
    if (scaleRatio == null || scaleRatio <= 0.0) {
      val updatedMsis = priorState.muscleStrengthIndices.map { msi ->
        if (msi.muscleId == muscleId && msi.anchorUnitClass == unitClass) {
          msi.copy(referenceExerciseId = newReferenceExerciseId, updatedAtUtc = nowUtcMillis)
        } else {
          msi
        }
      }
      return priorState.copy(muscleStrengthIndices = updatedMsis)
    }

    val updatedScales = priorState.muscleScales.map { scale ->
      if (scale.muscleId != muscleId) {
        scale
      } else {
        val rescaledSem = if (
          scale.exerciseId == newReferenceExerciseId &&
          scale.pinnedTupleKey == newRefScaleEntry.pinnedTupleKey
        ) {
          1.0
        } else {
          (scale.sem / scaleRatio).coerceAtLeast(CalibrationConstants.MIN_SEM)
        }
        scale.copy(sem = rescaledSem, updatedAtUtc = nowUtcMillis)
      }
    }

    val updatedMsis = priorState.muscleStrengthIndices.map { msi ->
      if (msi.muscleId == muscleId && msi.anchorUnitClass == unitClass) {
        msi.copy(
          referenceExerciseId = newReferenceExerciseId,
          msi = msi.msi * scaleRatio,
          updatedAtUtc = nowUtcMillis,
        )
      } else {
        msi
      }
    }

    return priorState.copy(
      muscleScales = updatedScales,
      muscleStrengthIndices = updatedMsis,
    )
  }

  fun applyReferenceEvaluations(
    initialSnapshot: CalibrationSnapshot,
    refContenders13w: List<ReferenceContender>,
    nowUtcMillis: Long,
    config: XpEconomyConfig,
  ): Pair<CalibrationSnapshot, Map<MajorMuscleGroup, String>> {
    var workingSnapshot = initialSnapshot
    val selectedReferences = LinkedHashMap<MajorMuscleGroup, String>()

    val muscleUnitPairs = (
      workingSnapshot.muscleStrengthIndices.map { it.muscleId to it.anchorUnitClass } +
        refContenders13w.map { it.muscleId to it.anchorUnitClass }
      ).distinct()

    for ((muscleId, unitClass) in muscleUnitPairs) {
      val currentMsi = workingSnapshot.muscleStrengthIndices.firstOrNull {
        it.muscleId == muscleId && it.anchorUnitClass == unitClass
      }
      val selected = selectReferenceAnchor(
        muscleId = muscleId,
        unitClass = unitClass,
        currentReferenceExerciseId = currentMsi?.referenceExerciseId,
        isManualOverride = currentMsi?.isManualOverride ?: false,
        contenders13w = refContenders13w,
        config = config,
      )
      val activeRefId = selected?.exerciseId ?: currentMsi?.referenceExerciseId
      if (activeRefId != null) {
        selectedReferences.putIfAbsent(muscleId, activeRefId)
      }
      if (currentMsi != null && selected != null && selected.exerciseId != currentMsi.referenceExerciseId) {
        workingSnapshot = rescaleForReferenceChange(
          muscleId = muscleId,
          unitClass = unitClass,
          newReferenceExerciseId = selected.exerciseId,
          priorState = workingSnapshot,
          nowUtcMillis = nowUtcMillis,
        )
      }
    }

    return workingSnapshot to selectedReferences
  }
}
