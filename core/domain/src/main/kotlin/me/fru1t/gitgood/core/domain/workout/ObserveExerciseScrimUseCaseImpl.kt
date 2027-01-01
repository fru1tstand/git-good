package me.fru1t.gitgood.core.domain.workout

import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.CatalogFilter
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.ExerciseScrimContext
import me.fru1t.gitgood.core.contracts.workout.GhostOverloadInput
import me.fru1t.gitgood.core.contracts.workout.GhostOverloadPreview
import me.fru1t.gitgood.core.contracts.workout.LiveAdjustmentChip
import me.fru1t.gitgood.core.contracts.workout.ObserveExerciseScrimUseCase
import me.fru1t.gitgood.core.contracts.workout.PredictionEngine
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.prediction.PredictionMath

/**
 * Observes full `View 8` Unified Exercise Bottom Scrim context and computes debounced
 * ghost `% Overload` previews.
 */
class ObserveExerciseScrimUseCaseImpl @Inject constructor(
  private val draftStore: DraftStore,
  private val exerciseStore: ExerciseStore,
  private val commitStore: CommitStore,
  private val calibrationStore: CalibrationStore,
  private val derivedCacheStore: DerivedCacheStore,
  private val recoveryStore: RecoveryStore,
  private val bodyweightStore: BodyweightStore,
  private val capacityEngine: CapacityEngine,
  private val predictionEngine: PredictionEngine,
  private val liveAdjustmentCache: LiveAdjustmentCache,
  private val dispatcherProvider: DispatcherProvider,
) : ObserveExerciseScrimUseCase {

  override fun observe(
    draftExerciseId: String,
    pinnedTupleKey: String?,
  ): Flow<ExerciseScrimContext?> =
    combine(
      draftStore.observeActiveDraft(),
      liveAdjustmentCache.chipsFlow,
      exerciseStore.observeCatalog(CatalogFilter(showHidden = true)),
    ) { draftAgg, chips, _ ->
      if (draftAgg == null) return@combine null
      buildContext(draftAgg, draftExerciseId, pinnedTupleKey, chips)
    }.flowOn(dispatcherProvider.default)

  override suspend fun computeGhostPreview(
    draftExerciseId: String,
    input: GhostOverloadInput,
  ): GhostOverloadPreview = withContext(dispatcherProvider.default) {
    val draftAgg = draftStore.getActiveDraft() ?: return@withContext GhostOverloadPreview()
    val exLoc = DraftTransformHelpers.findExerciseLocation(draftAgg, draftExerciseId)
      ?: return@withContext GhostOverloadPreview()
    val exDetail = exerciseStore.getExerciseWithVersions(exLoc.exerciseAgg.exercise.exerciseId)
      ?: return@withContext GhostOverloadPreview()

    val catalogById = exerciseStore.getAllExercises().associateBy { it.exercise.uuid }
    val calib = calibrationStore.getAllCalibrationState()
    val commits = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))
    val history = WorkoutAnalyticsHelpers.extractHistorySets(commits, exDetail.exercise.uuid, input.pinnedTupleKey)
    val windows = recoveryStore.getWindowsOverlapping(draftAgg.draft.originLocalDate, draftAgg.draft.originLocalDate)
    val deloadActive = WorkoutAnalyticsHelpers.isDeloadActive(windows, draftAgg.draft.originLocalDate)
    val bwEffKg = WorkoutAnalyticsHelpers.computeBodyweightEffKg(bodyweightStore, draftAgg.draft.originLocalDate)
    val intraFatigue = WorkoutAnalyticsHelpers.computeIntraSessionFatigueForExercise(
      draft = draftAgg,
      targetExerciseId = exDetail.exercise.uuid,
      catalogByExerciseId = catalogById,
      preFinalizationCalib = calib,
      capacityEngine = capacityEngine,
    )
    val exCalib = calib.exerciseCalibrations.firstOrNull {
      it.exerciseId == exDetail.exercise.uuid && it.pinnedTupleKey == input.pinnedTupleKey
    }
    val scales = calib.muscleScales.filter {
      it.exerciseId == exDetail.exercise.uuid && it.pinnedTupleKey == input.pinnedTupleKey
    }

    predictionEngine.computeGhostOverload(
      input = input.copy(stationSnapshot = input.stationSnapshot ?: exLoc.exerciseAgg.exercise.stationSnapshot),
      exercise = exDetail.exercise,
      activeVersion = exDetail.activeVersion,
      history = history,
      todayCompletedSets = exLoc.exerciseAgg.sets.filter { it.isCompleted },
      exerciseCalibration = exCalib,
      muscleScales = scales,
      muscleStrengthIndices = calib.muscleStrengthIndices,
      intraSessionFatigue = intraFatigue,
      deloadActive = deloadActive,
      bwEffKg = bwEffKg,
    )
  }

  private suspend fun buildContext(
    draftAgg: DraftAggregate,
    draftExerciseId: String,
    requestedTupleKey: String?,
    chips: Map<String, LiveAdjustmentChip>,
  ): ExerciseScrimContext? {
    val exLoc = DraftTransformHelpers.findExerciseLocation(draftAgg, draftExerciseId) ?: return null
    val draftEx = exLoc.exerciseAgg.exercise
    val detail = exerciseStore.getExerciseWithVersions(draftEx.exerciseId) ?: return null

    val catalogById = exerciseStore.getAllExercises().associateBy { it.exercise.uuid }
    val today = draftAgg.draft.originLocalDate
    val bwEffKg = WorkoutAnalyticsHelpers.computeBodyweightEffKg(bodyweightStore, today)
    val windows = recoveryStore.getWindowsOverlapping(today, today)
    val deloadActive = WorkoutAnalyticsHelpers.isDeloadActive(windows, today)
    val freshness = WorkoutAnalyticsHelpers.freshnessMapFromSnapshots(derivedCacheStore.getLatestSnapshots())
    val calib = calibrationStore.getAllCalibrationState()
    val commits = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))

    val allExHistory = WorkoutAnalyticsHelpers.extractHistorySets(commits, detail.exercise.uuid, null)
    val availableTuples = ScrimAnalyticsBuilder.availableTuples(allExHistory, exLoc.exerciseAgg.sets)
    val selectedTuple = requestedTupleKey ?: exLoc.exerciseAgg.sets.firstOrNull()?.pinnedTupleKey ?: ""
    val tupleHistory = allExHistory.filter { it.pinnedTupleKey == selectedTuple }

    val exCalib = calib.exerciseCalibrations.firstOrNull {
      it.exerciseId == detail.exercise.uuid && it.pinnedTupleKey == selectedTuple
    }
    val scales = calib.muscleScales.filter {
      it.exerciseId == detail.exercise.uuid && it.pinnedTupleKey == selectedTuple
    }
    val ke = exCalib?.ke ?: PredictionMath.DEFAULT_DECAY_KE
    val intraFatigue = WorkoutAnalyticsHelpers.computeIntraSessionFatigueForExercise(
      draft = draftAgg,
      targetExerciseId = detail.exercise.uuid,
      catalogByExerciseId = catalogById,
      preFinalizationCalib = calib,
      capacityEngine = capacityEngine,
    )

    val baselinePrediction = predictionEngine.predictSetTargets(
      exercise = detail.exercise,
      activeVersion = detail.activeVersion,
      pinnedTupleKey = selectedTuple,
      history = tupleHistory,
      exerciseCalibration = exCalib,
      muscleScales = scales,
      muscleStrengthIndices = calib.muscleStrengthIndices,
      muscleFreshness = freshness,
      intraSessionFatigue = intraFatigue,
      effortSlider = draftAgg.draft.effortSlider,
      deloadActive = deloadActive,
      stationSnapshot = draftEx.stationSnapshot,
      bwEffKg = bwEffKg,
    )

    val primaryMuscles = detail.activeVersion.majorSubregionRatios.primaryMuscles()
    val isFirstFresh = primaryMuscles.all { (freshness[it] ?: 0.0) >= 0.0 } &&
      draftAgg.sections.flatMap { it.exercises }.takeWhile { it.exercise.id != draftExerciseId }
        .none { prior ->
          val priorMuscles = catalogById[prior.exercise.exerciseId]?.activeVersion?.majorSubregionRatios?.primaryMuscles().orEmpty()
          prior.sets.any { it.isCompleted } && (priorMuscles intersect primaryMuscles).isNotEmpty()
        }

    val quickAddPills = QuickAddPillType.entries.map { pillType ->
      predictionEngine.computeQuickAddSets(
        pillType = pillType,
        exercise = detail.exercise,
        activeVersion = detail.activeVersion,
        pinnedTupleKey = selectedTuple,
        history = tupleHistory,
        todaySets = exLoc.exerciseAgg.sets,
        exerciseCalibration = exCalib,
        muscleScales = scales,
        muscleStrengthIndices = calib.muscleStrengthIndices,
        muscleFreshness = freshness,
        intraSessionFatigue = intraFatigue,
        effortSlider = draftAgg.draft.effortSlider,
        isFirstExerciseOfFreshMajorMuscle = isFirstFresh,
        deloadActive = deloadActive,
        stationSnapshot = draftEx.stationSnapshot,
        bwEffKg = bwEffKg,
      )
    }

    val historyDays = ScrimAnalyticsBuilder.buildHistoryDays(commits, detail.exercise.uuid, selectedTuple)
    val (est1RmTrend, volumeTrend) = ScrimAnalyticsBuilder.buildTrends(
      historyDays = historyDays,
      unitClass = detail.activeVersion.measurementProfile.anchorUnitClass,
      ke = ke,
    )

    return ExerciseScrimContext(
      draftExerciseId = draftExerciseId,
      exerciseId = detail.exercise.uuid,
      canonicalName = detail.exercise.canonicalName,
      customSectionTitle = draftEx.customSectionTitle,
      setupNotes = draftEx.setupNotesOverride ?: detail.exercise.setupNotes,
      draftRestSeconds = draftEx.restSecondsOverride
        ?: detail.exercise.defaultRestSeconds
        ?: XpEconomyConfig.Default.fallbackRestSeconds,
      activeVersion = detail.activeVersion,
      stationSnapshot = draftEx.stationSnapshot,
      defaultLoadMode = detail.exercise.defaultLoadMode,
      bodyweightFraction = detail.exercise.bodyweightFraction,
      targetZone = draftEx.targetZone,
      bwEffKg = bwEffKg,
      isCutShort = draftEx.isCutShort,
      todaySets = ScrimAnalyticsBuilder.buildTodaySetItems(exLoc.exerciseAgg, detail, tupleHistory, ke, bwEffKg, chips),
      quickAddPills = quickAddPills,
      availablePinnedTuples = availableTuples,
      selectedPinnedTupleKey = selectedTuple,
      intraSessionFatigue = intraFatigue,
      projectionCurvePoints = ScrimAnalyticsBuilder.buildProjectionCurve(
        baselinePrediction.estimated1RmSi, ke, detail, draftEx.stationSnapshot, bwEffKg,
      ),
      multiDayHistory = historyDays,
      prTable = ScrimAnalyticsBuilder.buildPrTable(commits, detail.exercise.uuid, selectedTuple),
      est1RmTrend = est1RmTrend,
      volumeTrend = volumeTrend,
      calibrationCard = ScrimAnalyticsBuilder.buildCalibrationCard(detail, selectedTuple, calib, baselinePrediction.predictionTier),
      versionHistory = ScrimAnalyticsBuilder.buildVersionHistory(detail),
      hasSetupNotesOverride = draftEx.setupNotesOverride != null,
      effortSlider = draftAgg.draft.effortSlider,
      isEffortLocked = draftAgg.draft.isEffortLocked,
      preferredSpeedUnit = detail.exercise.preferredSpeedUnit,
    )
  }
}
