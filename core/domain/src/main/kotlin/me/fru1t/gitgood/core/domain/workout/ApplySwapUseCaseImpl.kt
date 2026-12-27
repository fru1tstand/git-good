package me.fru1t.gitgood.core.domain.workout

import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.ApplySwapUseCase
import me.fru1t.gitgood.core.contracts.workout.CatalogExerciseInput
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.PredictionEngine
import me.fru1t.gitgood.core.contracts.workout.SwapCandidate
import me.fru1t.gitgood.core.contracts.workout.SwapFilters
import me.fru1t.gitgood.core.contracts.workout.SwapScope
import me.fru1t.gitgood.core.model.LoadMode

/**
 * Ranks Smart Swap replacement candidates via [PredictionEngine.scoreSwapCandidates] and applies
 * either [SwapScope.THIS_SET_ONLY] or [SwapScope.REMAINING_SETS] without mutating completed sets
 * or underlying [WorkoutTemplate] definitions.
 */
class ApplySwapUseCaseImpl @Inject constructor(
  private val draftStore: DraftStore,
  private val exerciseStore: ExerciseStore,
  private val commitStore: CommitStore,
  private val calibrationStore: CalibrationStore,
  private val derivedCacheStore: DerivedCacheStore,
  private val recoveryStore: RecoveryStore,
  private val bodyweightStore: BodyweightStore,
  private val preferencesStore: PreferencesStore,
  private val capacityEngine: CapacityEngine,
  private val predictionEngine: PredictionEngine,
  private val liveAdjustmentCache: LiveAdjustmentCache,
  private val transactionRunner: TransactionRunner,
  private val clockProvider: ClockProvider,
  private val dispatcherProvider: DispatcherProvider,
) : ApplySwapUseCase {

  override suspend fun getRankedCandidates(
    draftSetId: String,
    filters: SwapFilters,
  ): AppResult<List<SwapCandidate>> = withContext(dispatcherProvider.default) {
    val draftAgg = draftStore.getActiveDraft()
      ?: return@withContext AppResult.Err(AppError.NotFound("Draft", "active"))
    val loc = DraftTransformHelpers.findSetLocation(draftAgg, draftSetId)
      ?: return@withContext AppResult.Err(AppError.NotFound("DraftSet", draftSetId))

    val allCatalog = exerciseStore.getAllExercises()
    val byId = allCatalog.associateBy { it.exercise.uuid }
    val sourceInfo = byId[loc.exerciseAgg.exercise.exerciseId]
      ?: return@withContext AppResult.Err(AppError.NotFound("Exercise", loc.exerciseAgg.exercise.exerciseId))

    val today = draftAgg.draft.originLocalDate
    val windows = recoveryStore.getWindowsOverlapping(today, today)
    val injuries = WorkoutAnalyticsHelpers.resolveInjuries(windows, today)
    val deloadActive = WorkoutAnalyticsHelpers.isDeloadActive(windows, today)
    val calib = calibrationStore.getAllCalibrationState()
    val commits = commitStore.getCommitsFromDate(today.minusDays(180))

    val candidateHistories = allCatalog.associate { entry ->
      entry.exercise.uuid to WorkoutAnalyticsHelpers.extractHistorySets(commits, entry.exercise.uuid, "")
    }
    val candidateCalibs = calib.exerciseCalibrations
      .filter { it.pinnedTupleKey == "" }
      .associateBy { it.exerciseId }
    val familiesById = exerciseStore.observeFamilies().first().associateBy { it.id }
    val bwEffKg = WorkoutAnalyticsHelpers.computeBodyweightEffKg(bodyweightStore, today)

    val scored = predictionEngine.scoreSwapCandidates(
      sourceExercise = sourceInfo.exercise,
      sourceVersion = sourceInfo.activeVersion,
      candidates = allCatalog.map { CatalogExerciseInput(it.exercise, it.activeVersion) },
      activeInjuredMuscles = injuries.injuredMuscles,
      activeInjuredExercises = injuries.injuredExercises,
      candidateHistories = candidateHistories,
      candidateCalibrations = candidateCalibs,
      muscleScales = calib.muscleScales,
      muscleStrengthIndices = calib.muscleStrengthIndices,
      familiesById = familiesById,
      effortSlider = draftAgg.draft.effortSlider,
      deloadActive = deloadActive,
      bwEffKg = bwEffKg,
    )

    val queryTrimmed = filters.query.trim().lowercase()
    val filtered = scored.filter { cand ->
      val hiddenOk = filters.showHidden || !cand.isHidden
      val familyOk = !filters.sameFamilyOnly || cand.sameFamily
      val subOk = !filters.sameSubRegionOnly || cand.sameSubRegion
      val equipOk = filters.equipmentFilter == null || cand.equipmentType == filters.equipmentFilter
      val queryOk = if (queryTrimmed.isEmpty()) {
        true
      } else {
        val ex = byId[cand.exerciseId]?.exercise
        cand.canonicalName.lowercase().contains(queryTrimmed) ||
          (ex?.synonyms?.any { it.lowercase().contains(queryTrimmed) } == true)
      }
      hiddenOk && familyOk && subOk && equipOk && queryOk
    }

    AppResult.Ok(filtered)
  }

  override suspend fun applySwap(
    draftSetId: String,
    replacementExerciseId: String,
    scope: SwapScope,
  ): AppResult<Unit> = withContext(dispatcherProvider.io) {
    val draftAgg = draftStore.getActiveDraft()
      ?: return@withContext AppResult.Err(AppError.NotFound("Draft", "active"))
    val loc = DraftTransformHelpers.findSetLocation(draftAgg, draftSetId)
      ?: return@withContext AppResult.Err(AppError.NotFound("DraftSet", draftSetId))
    if (loc.set.isCompleted) {
      return@withContext AppResult.Err(
        AppError.ValidationError("draftSetId", "Cannot swap an already completed set."),
      )
    }

    val replacement = exerciseStore.getExerciseWithVersions(replacementExerciseId)
      ?: return@withContext AppResult.Err(AppError.NotFound("Exercise", replacementExerciseId))

    val catalogById = exerciseStore.getAllExercises().associateBy { it.exercise.uuid }
    val presetsById = WorkoutAnalyticsHelpers.loadPresetsById(exerciseStore)
    val prefs = preferencesStore.getPreferences()
    val replacementStation = WorkoutAnalyticsHelpers.resolveStationSnapshot(
      exercise = replacement.exercise,
      activeVersion = replacement.activeVersion,
      presetsById = presetsById,
      unitSystem = prefs.unitSystem,
    )

    val today = draftAgg.draft.originLocalDate
    val windows = recoveryStore.getWindowsOverlapping(today, today)
    val deloadActive = WorkoutAnalyticsHelpers.isDeloadActive(windows, today)
    val snapshots = derivedCacheStore.getLatestSnapshots()
    val freshness = WorkoutAnalyticsHelpers.freshnessMapFromSnapshots(snapshots)
    val calib = calibrationStore.getAllCalibrationState()
    val commits = commitStore.getCommitsFromDate(today.minusDays(180))
    val bwEffKg = WorkoutAnalyticsHelpers.computeBodyweightEffKg(bodyweightStore, today)
    val intraFatigue = WorkoutAnalyticsHelpers.computeIntraSessionFatigueForExercise(
      draft = draftAgg,
      targetExerciseId = replacement.exercise.uuid,
      catalogByExerciseId = catalogById,
      preFinalizationCalib = calib,
      capacityEngine = capacityEngine,
    )
    val history = WorkoutAnalyticsHelpers.extractHistorySets(commits, replacement.exercise.uuid, "")
    val exCalib = calib.exerciseCalibrations.firstOrNull {
      it.exerciseId == replacement.exercise.uuid && it.pinnedTupleKey == ""
    }
    val scales = calib.muscleScales.filter {
      it.exerciseId == replacement.exercise.uuid && it.pinnedTupleKey == ""
    }
    val targetR = loc.set.plannedReactive ?: 10
    val predicted = predictionEngine.predictSetTargets(
      exercise = replacement.exercise,
      activeVersion = replacement.activeVersion,
      pinnedTupleKey = "",
      history = history,
      exerciseCalibration = exCalib,
      muscleScales = scales,
      muscleStrengthIndices = calib.muscleStrengthIndices,
      muscleFreshness = freshness,
      intraSessionFatigue = intraFatigue,
      effortSlider = draftAgg.draft.effortSlider,
      deloadActive = deloadActive,
      targetReactiveMin = targetR,
      targetReactiveMax = targetR,
      stationSnapshot = replacementStation,
      bwEffKg = bwEffKg,
    )

    val targetIsUnilateral = replacement.exercise.defaultLoadMode == LoadMode.INDEPENDENT_PER_SIDE
    val keepCardioZone = replacement.activeVersion.measurementProfile.isSteadyStateCardio
    val nowUtc = clockProvider.nowUtcMillis()
    val updatedDraft: DraftAggregate = when (scope) {
      SwapScope.THIS_SET_ONLY -> {
        liveAdjustmentCache.removeChip(draftSetId)
        DraftTransformHelpers.updateSetInDraft(draftAgg, draftSetId) { set ->
          set.copy(
            exerciseVersionId = replacement.activeVersion.id,
            pinnedTupleKey = "",
            pinnedValues = emptyMap(),
            plannedAnchor = predicted.predictedAnchor,
            plannedReactive = predicted.predictedReactive,
            isUnilateralSplit = targetIsUnilateral,
            plannedReactiveLeft = if (targetIsUnilateral) predicted.predictedReactive else null,
            plannedReactiveRight = if (targetIsUnilateral) predicted.predictedReactive else null,
            actualReactiveLeft = if (targetIsUnilateral) set.actualReactiveLeft else null,
            actualReactiveRight = if (targetIsUnilateral) set.actualReactiveRight else null,
            targetZone = if (keepCardioZone) set.targetZone else null,
            stationSnapshot = replacementStation,
            wasSwapped = true,
            predictionTier = predicted.predictionTier,
          )
        }
      }

      SwapScope.REMAINING_SETS -> SwapScopeHelper.applyRemainingSetsSwap(
        draftAgg = draftAgg,
        loc = loc,
        replacement = replacement,
        replacementStation = replacementStation,
        predictedAnchor = predicted.predictedAnchor,
        predictedReactive = predicted.predictedReactive,
        predictionTier = predicted.predictionTier,
        liveAdjustmentCache = liveAdjustmentCache,
      )
    }.let { it.copy(draft = it.draft.copy(lastActivityAtUtc = nowUtc)) }

    transactionRunner.inTransaction {
      draftStore.upsertDraft(updatedDraft)
    }
    AppResult.Ok(Unit)
  }
}
