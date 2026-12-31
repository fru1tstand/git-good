package me.fru1t.gitgood.engine.calibration

import javax.inject.Inject
import me.fru1t.gitgood.core.contracts.datalab.CalibrationEngine
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSetInput
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CalibrationUpdateResult
import me.fru1t.gitgood.core.contracts.datalab.ReferenceContender
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Pure stateless calibration engine (`:engine:calibration`) handling working-set RIR inference,
 * `k_e` / `s_{e,m}` EMA updates with adaptive clamping, and 13-week `+2` reference anchor
 * selection & continuity rescaling.
 */
class CalibrationEngineImpl @Inject constructor() : CalibrationEngine {

  override fun inferSetRirs(
    sets: List<CommitSet>,
    explicitRirFeedback: RirFeedback?,
    effortSlider: Int,
    config: XpEconomyConfig,
  ): Map<String, Double> = inferWorkingSetRirs(
    sets = sets,
    explicitRirFeedback = explicitRirFeedback,
    config = config,
  )

  override fun selectReferenceAnchor(
    muscleId: MajorMuscleGroup,
    unitClass: AnchorUnitClass,
    currentReferenceExerciseId: String?,
    isManualOverride: Boolean,
    contenders13w: List<ReferenceContender>,
    config: XpEconomyConfig,
  ): ReferenceContender? = ReferenceAnchorSolver.selectReferenceAnchor(
    muscleId = muscleId,
    unitClass = unitClass,
    currentReferenceExerciseId = currentReferenceExerciseId,
    isManualOverride = isManualOverride,
    contenders13w = contenders13w,
    config = config,
  )

  override fun rescaleForReferenceChange(
    muscleId: MajorMuscleGroup,
    unitClass: AnchorUnitClass,
    newReferenceExerciseId: String,
    priorState: CalibrationSnapshot,
    nowUtcMillis: Long,
  ): CalibrationSnapshot = ReferenceAnchorSolver.rescaleForReferenceChange(
    muscleId = muscleId,
    unitClass = unitClass,
    newReferenceExerciseId = newReferenceExerciseId,
    priorState = priorState,
    nowUtcMillis = nowUtcMillis,
  )

  override fun updateCalibration(
    workingSets: List<CalibrationSetInput>,
    sentiment: WorkoutSentiment?,
    priorState: CalibrationSnapshot,
    refContenders13w: List<ReferenceContender>,
    nowUtcMillis: Long,
    config: XpEconomyConfig,
  ): CalibrationUpdateResult {
    val state = MutableCalibrationState.fromSnapshot(priorState)
    val touchedExerciseTuples = LinkedHashSet<ExerciseTupleKey>()
    val touchedMuscleScales = LinkedHashMap<ExerciseTupleKey, MutableSet<MajorMuscleGroup>>()

    val groupedInputs = workingSets.groupBy {
      ExerciseTupleKey(it.exercise.uuid, it.set.pinnedTupleKey)
    }

    for ((tupleKey, groupInputs) in groupedInputs) {
      CalibrationUpdater.updateExerciseTupleGroup(
        tupleKey = tupleKey,
        groupInputs = groupInputs,
        sentiment = sentiment,
        nowUtcMillis = nowUtcMillis,
        config = config,
        state = state,
        touchedExerciseTuples = touchedExerciseTuples,
        touchedMuscleScales = touchedMuscleScales,
      )
    }

    val (finalSnapshot, selectedReferences) = ReferenceAnchorSolver.applyReferenceEvaluations(
      initialSnapshot = state.toSnapshot(),
      refContenders13w = refContenders13w,
      nowUtcMillis = nowUtcMillis,
      config = config,
    )

    val unitClassByTuple = groupedInputs.mapValues { (_, list) ->
      list.last().version.measurementProfile.anchorUnitClass
    }

    val diff = buildCalibrationDiff(
      priorState = priorState,
      finalState = finalSnapshot,
      touchedExerciseTuples = touchedExerciseTuples,
      touchedMuscleScales = touchedMuscleScales,
      unitClassByTuple = unitClassByTuple,
    )

    return CalibrationUpdateResult(
      updatedSnapshot = finalSnapshot,
      diff = diff,
      selectedReferences = selectedReferences,
    )
  }
}
