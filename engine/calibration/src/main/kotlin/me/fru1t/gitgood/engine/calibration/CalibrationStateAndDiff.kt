package me.fru1t.gitgood.engine.calibration

import kotlin.math.abs
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseCalibrationDelta
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.FrozenCalibrationDiff
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleScaleDelta
import me.fru1t.gitgood.core.model.MuscleStrengthIndex

internal data class ExerciseTupleKey(
  val exerciseId: String,
  val pinnedTupleKey: String,
)

internal data class ScaleKey(
  val exerciseId: String,
  val pinnedTupleKey: String,
  val muscleId: MajorMuscleGroup,
)

internal class MutableCalibrationState(
  val calibrations: MutableMap<ExerciseTupleKey, ExerciseCalibration>,
  val scales: MutableMap<ScaleKey, ExerciseMuscleScale>,
  val msis: MutableMap<Pair<MajorMuscleGroup, AnchorUnitClass>, MuscleStrengthIndex>,
) {
  fun toSnapshot(): CalibrationSnapshot = CalibrationSnapshot(
    exerciseCalibrations = calibrations.values.toList(),
    muscleScales = scales.values.toList(),
    muscleStrengthIndices = msis.values.toList(),
  )

  companion object {
    fun fromSnapshot(snapshot: CalibrationSnapshot): MutableCalibrationState =
      MutableCalibrationState(
        calibrations = snapshot.exerciseCalibrations.associateByTo(LinkedHashMap()) {
          ExerciseTupleKey(it.exerciseId, it.pinnedTupleKey)
        },
        scales = snapshot.muscleScales.associateByTo(LinkedHashMap()) {
          ScaleKey(it.exerciseId, it.pinnedTupleKey, it.muscleId)
        },
        msis = snapshot.muscleStrengthIndices.associateByTo(LinkedHashMap()) {
          it.muscleId to it.anchorUnitClass
        },
      )
  }
}

internal fun buildCalibrationDiff(
  priorState: CalibrationSnapshot,
  finalState: CalibrationSnapshot,
  touchedExerciseTuples: Set<ExerciseTupleKey>,
  touchedMuscleScales: Map<ExerciseTupleKey, Set<MajorMuscleGroup>>,
  unitClassByTuple: Map<ExerciseTupleKey, AnchorUnitClass> = emptyMap(),
): FrozenCalibrationDiff {
  val priorCalibs = priorState.exerciseCalibrations.associateBy {
    ExerciseTupleKey(it.exerciseId, it.pinnedTupleKey)
  }
  val finalCalibs = finalState.exerciseCalibrations.associateBy {
    ExerciseTupleKey(it.exerciseId, it.pinnedTupleKey)
  }
  val priorScales = priorState.muscleScales.associateBy {
    ScaleKey(it.exerciseId, it.pinnedTupleKey, it.muscleId)
  }
  val finalScales = finalState.muscleScales.associateBy {
    ScaleKey(it.exerciseId, it.pinnedTupleKey, it.muscleId)
  }
  val priorMsis = priorState.muscleStrengthIndices.associateBy {
    it.muscleId to it.anchorUnitClass
  }
  val finalMsis = finalState.muscleStrengthIndices.associateBy {
    it.muscleId to it.anchorUnitClass
  }

  val changedScaleTuples = finalScales.entries
    .filter { (key, finalScale) ->
      val prev = priorScales[key]
      prev == null || abs(prev.sem - finalScale.sem) > 1e-12
    }
    .map { ExerciseTupleKey(it.key.exerciseId, it.key.pinnedTupleKey) }

  val allDiffTuples = (touchedExerciseTuples + changedScaleTuples).distinct()
  val deltas = allDiffTuples.map { tupleKey ->
    val prevCalib = priorCalibs[tupleKey]
    val nextCalib = finalCalibs[tupleKey]
    val touchedMuscles = touchedMuscleScales[tupleKey].orEmpty()
    val unitClass = unitClassByTuple[tupleKey] ?: AnchorUnitClass.MASS_KG

    val relevantMuscles = finalScales.keys
      .filter { it.exerciseId == tupleKey.exerciseId && it.pinnedTupleKey == tupleKey.pinnedTupleKey }
      .filter { key ->
        val prevSem = priorScales[key]?.sem
        val nextSem = finalScales[key]?.sem
        key.muscleId in touchedMuscles ||
          prevSem == null ||
          (nextSem != null && abs(prevSem - nextSem) > 1e-12)
      }
      .map { it.muscleId }
      .distinct()

    val muscleDeltas = relevantMuscles.mapNotNull { muscleId ->
      val scaleKey = ScaleKey(tupleKey.exerciseId, tupleKey.pinnedTupleKey, muscleId)
      val nextScale = finalScales[scaleKey] ?: return@mapNotNull null
      MuscleScaleDelta(
        muscleId = muscleId,
        previousSem = priorScales[scaleKey]?.sem,
        newSem = nextScale.sem,
        previousMsi = priorMsis[muscleId to unitClass]?.msi,
        newMsi = finalMsis[muscleId to unitClass]?.msi,
      )
    }

    val previousA1eSi = if (prevCalib != null) {
      muscleDeltas.mapNotNull { d ->
        val prevSem = d.previousSem
        val prevMsi = d.previousMsi
        if (prevSem != null && prevMsi != null) prevSem * prevMsi else null
      }.minOrNull()
    } else {
      null
    }
    val newA1eSi = muscleDeltas.mapNotNull { d -> d.newMsi?.let { d.newSem * it } }.minOrNull()

    ExerciseCalibrationDelta(
      exerciseId = tupleKey.exerciseId,
      pinnedTupleKey = tupleKey.pinnedTupleKey,
      previousKe = prevCalib?.ke,
      newKe = nextCalib?.ke ?: prevCalib?.ke ?: CalibrationConstants.DEFAULT_KE,
      muscleScaleDeltas = muscleDeltas,
      previousA1eSi = previousA1eSi,
      newA1eSi = newA1eSi,
    )
  }

  return FrozenCalibrationDiff(exerciseDeltas = deltas)
}
