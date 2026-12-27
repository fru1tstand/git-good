package me.fru1t.gitgood.core.domain.workout

import java.util.UUID
import javax.inject.Inject
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.PredictionTelemetry
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.engine.prediction.PredictionMath

internal data class CompletionSideEffectsData(
  val prFlags: Set<PrType>,
  val telemetry: PredictionTelemetry?,
  val exCalibration: ExerciseCalibration?,
)

/** Evaluates canonical-SI PRs and builds [PredictionTelemetry] on set completion. */
class CompleteSetHelper @Inject constructor(
  private val commitStore: CommitStore,
  private val calibrationStore: CalibrationStore,
  private val bodyweightStore: BodyweightStore,
  private val capacityEngine: CapacityEngine,
) {

  internal suspend fun evaluatePrAndTelemetry(
    draftAgg: DraftAggregate,
    exerciseAgg: DraftExerciseAggregate,
    completedSet: DraftSet,
    exInfo: ExerciseWithActiveVersion?,
    byExerciseId: Map<String, ExerciseWithActiveVersion>,
    nowUtc: Long,
  ): CompletionSideEffectsData {
    val draftEx = exerciseAgg.exercise
    val ownerExerciseId = exInfo?.exercise?.uuid ?: draftEx.exerciseId
    val activeVersion = exInfo?.activeVersion
    val unitClass = activeVersion?.measurementProfile?.anchorUnitClass ?: AnchorUnitClass.MASS_KG
    val bwFrac = exInfo?.exercise?.bodyweightFraction ?: completedSet.stationSnapshot.bodyweightFraction
    val bwEffKg = WorkoutAnalyticsHelpers.computeBodyweightEffKg(bodyweightStore, draftAgg.draft.originLocalDate)
    val resolvedAnchor = completedSet.actualAnchor ?: 0.0
    val resolvedReactive = completedSet.actualReactive ?: 0

    val effectiveSi = WorkoutAnalyticsHelpers.resolveEffectiveLoadSi(
      rawAnchor = resolvedAnchor,
      station = completedSet.stationSnapshot,
      anchorUnitClass = unitClass,
      bodyweightFraction = bwFrac,
      bwEffKg = bwEffKg,
    )

    val calib = calibrationStore.getAllCalibrationState()
    val exCalib = calib.exerciseCalibrations.firstOrNull {
      it.exerciseId == ownerExerciseId && it.pinnedTupleKey == completedSet.pinnedTupleKey
    }
    val ke = exCalib?.ke ?: PredictionMath.DEFAULT_DECAY_KE
    val commits = commitStore.getCommitsFromDate(draftAgg.draft.originLocalDate.minusDays(3650))
    val history = WorkoutAnalyticsHelpers.extractHistorySets(commits, ownerExerciseId, completedSet.pinnedTupleKey)
    val priorDraftCompleted = PrEvaluationHelper.toDraftBaselineRecords(
      sets = exerciseAgg.sets.filter {
        it.isCompleted && it.id != completedSet.id && it.pinnedTupleKey == completedSet.pinnedTupleKey
      },
      isCutShort = draftEx.isCutShort,
      anchorUnitClass = unitClass,
      bodyweightFraction = bwFrac,
      bwEffKg = bwEffKg,
    )
    val prFlags = PrEvaluationHelper.evaluatePrFlags(
      candidateEffectiveSi = effectiveSi,
      candidateReactive = resolvedReactive,
      isUnilateralSplit = completedSet.isUnilateralSplit,
      leftReactive = completedSet.actualReactiveLeft,
      rightReactive = completedSet.actualReactiveRight,
      anchorUnitClass = unitClass,
      priorBaselines = PrEvaluationHelper.toHistoryBaselineRecords(history) + priorDraftCompleted,
      ke = ke,
      isEligibleByAttribute = completedSet.attributes.isEligibleForPr,
      isCutShort = draftEx.isCutShort,
    )

    val intraFatigue = WorkoutAnalyticsHelpers.computeIntraSessionFatigueForExercise(
      draft = draftAgg,
      targetExerciseId = ownerExerciseId,
      catalogByExerciseId = byExerciseId,
      preFinalizationCalib = calib,
      capacityEngine = capacityEngine,
      excludeSetId = completedSet.id,
    )

    val telemetry = if (completedSet.attributes.isWorkingSet) {
      PredictionTelemetry(
        id = "tele_${UUID.randomUUID()}",
        commitSetId = null,
        exerciseId = ownerExerciseId,
        exerciseVersionId = completedSet.exerciseVersionId,
        pinnedTupleKey = completedSet.pinnedTupleKey,
        predictedAnchor = completedSet.plannedAnchor ?: 0.0,
        predictedReactive = completedSet.plannedReactive ?: 0,
        predictionTier = completedSet.predictionTier,
        actualAnchor = resolvedAnchor,
        actualReactive = resolvedReactive,
        effortSlider = draftAgg.draft.effortSlider,
        intraSessionFatigue = intraFatigue,
        rirFeedback = draftEx.rirFeedback,
        recordedAtUtc = nowUtc,
      )
    } else {
      null
    }

    return CompletionSideEffectsData(prFlags, telemetry, exCalib)
  }
}
