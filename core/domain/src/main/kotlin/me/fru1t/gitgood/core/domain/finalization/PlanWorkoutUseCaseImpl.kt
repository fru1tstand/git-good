package me.fru1t.gitgood.core.domain.finalization

import javax.inject.Inject
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.branches.AnonymizedCatalogExercise
import me.fru1t.gitgood.core.contracts.branches.AnonymizedTrainingState
import me.fru1t.gitgood.core.contracts.branches.BranchPrompt
import me.fru1t.gitgood.core.contracts.branches.BranchProposal
import me.fru1t.gitgood.core.contracts.branches.GeminiGateway
import me.fru1t.gitgood.core.contracts.branches.PlanWorkoutUseCase
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.CatalogExerciseInput
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints
import me.fru1t.gitgood.core.contracts.workout.PredictionEngine
import me.fru1t.gitgood.core.contracts.workout.WorkoutPlanProposal
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Generates competing single-workout plans (Local Deterministic via [PredictionEngine] vs.
 * anonymized Gemini AI via [GeminiGateway]) and `2..7` template Gemini Branch proposals (`Views 16–17`).
 */
class PlanWorkoutUseCaseImpl @Inject constructor(
  private val predictionEngine: PredictionEngine,
  private val geminiGateway: GeminiGateway,
  private val exerciseStore: ExerciseStore,
  private val derivedCacheStore: DerivedCacheStore,
  private val recoveryStore: RecoveryStore,
  private val calibrationStore: CalibrationStore,
  private val commitStore: CommitStore,
  private val preferencesStore: PreferencesStore,
  private val clockProvider: ClockProvider,
) : PlanWorkoutUseCase {

  override suspend fun generateLocal(constraints: PlannerConstraints): WorkoutPlanProposal {
    val today = clockProvider.currentLocalDate()
    val allExercises = exerciseStore.getAllExercises()
    val catalog = allExercises.map { CatalogExerciseInput(it.exercise, it.activeVersion) }
    val recovery = FinalizationEvaluators.resolveActiveRecovery(
      localDate = today,
      windows = recoveryStore.getWindowsOverlapping(today, today),
    )
    val snapshots = derivedCacheStore.getLatestSnapshots()
    val freshness = snapshots.associate { it.muscleId to it.freshness }
    val neglect = snapshots.associate { it.muscleId to it.neglectRatio }
    val calib = calibrationStore.getAllCalibrationState()

    val commits = commitStore.getCommitsFromDate(today.minusDays(90))
    val historiesByExercise = LinkedHashMap<String, MutableList<CommitSet>>()
    for (commitAgg in commits) {
      for (seg in commitAgg.segments) {
        if (seg.segment.finalizationStatus != FinalizationStatus.FINALIZED) continue
        for (sec in seg.sections) {
          for (ex in sec.exercises) {
            historiesByExercise.getOrPut(ex.exercise.exerciseId) { mutableListOf() }
              .addAll(ex.sets)
          }
        }
      }
    }
    val calibrationsByExercise = calib.exerciseCalibrations
      .filter { it.pinnedTupleKey.isEmpty() }
      .associateBy { it.exerciseId }

    return predictionEngine.generateLocalWorkoutPlan(
      constraints = constraints,
      catalog = catalog,
      muscleFreshness = freshness,
      muscleNeglectRatios = neglect,
      injuredMuscles = recovery.injuredMuscles,
      injuredExercises = recovery.injuredExercises,
      deloadActive = recovery.isDeloadActive,
      defaultRestSeconds = XpEconomyConfig.Default.fallbackRestSeconds,
      historiesByExercise = historiesByExercise,
      calibrationsByExercise = calibrationsByExercise,
      muscleStrengthIndices = calib.muscleStrengthIndices,
    )
  }

  override suspend fun generateGemini(
    constraints: PlannerConstraints,
    refinement: String?,
  ): AppResult<WorkoutPlanProposal> {
    val allExercises = exerciseStore.getAllExercises()
    val anonymized = buildAnonymizedState(allExercises, constraints.catalogScope)

    return when (val result = geminiGateway.generateSingleWorkoutPlan(
      constraints = constraints,
      anonymizedState = anonymized,
      scope = constraints.catalogScope,
      refinement = refinement,
    )) {
      is AppResult.Err -> result
      is AppResult.Ok -> {
        val calib = calibrationStore.getAllCalibrationState()
        GeminiPlanMapper.mapAndValidateWorkoutDto(
          dto = result.value,
          exercisesById = allExercises.associateBy { it.exercise.uuid },
          calib = calib,
          freshness = anonymized.muscleFreshness,
          deloadActive = anonymized.deloadActive,
          effortSlider = constraints.effortSlider,
          predictionEngine = predictionEngine,
        )
      }
    }
  }

  override suspend fun generateBranchGemini(
    prompt: BranchPrompt,
    refinement: String?,
  ): AppResult<BranchProposal> {
    val allExercises = exerciseStore.getAllExercises()
    val anonymized = buildAnonymizedState(allExercises, prompt.catalogScope)

    return when (val result = geminiGateway.generateBranchProposal(
      prompt = prompt,
      anonymizedState = anonymized,
      refinement = refinement,
    )) {
      is AppResult.Err -> result
      is AppResult.Ok -> {
        val prefs = preferencesStore.getPreferences()
        val familiesById = exerciseStore.observeFamilies().first().associateBy { it.id }
        GeminiPlanMapper.mapAndValidateBranchDto(
          dto = result.value,
          exercisesById = allExercises.associateBy { it.exercise.uuid },
          baseNonagonShares = prefs.nonagonTargetSharesMap,
          targetSubRegionShares = prefs.subRegionTargetSharesMap,
          familiesById = familiesById,
        )
      }
    }
  }

  private suspend fun buildAnonymizedState(
    allExercises: List<ExerciseWithActiveVersion>,
    scope: CatalogScope,
  ): AnonymizedTrainingState {
    val today = clockProvider.currentLocalDate()
    val recovery = FinalizationEvaluators.resolveActiveRecovery(
      localDate = today,
      windows = recoveryStore.getWindowsOverlapping(today, today),
    )
    val snapshots = derivedCacheStore.getLatestSnapshots()
    val visibleCatalog = allExercises
      .filter { scope == CatalogScope.FULL_CATALOG_AND_WEB || !it.exercise.isHidden }
      .map { entry ->
        AnonymizedCatalogExercise(
          exerciseId = entry.exercise.uuid,
          canonicalName = entry.exercise.canonicalName,
          movementVerb = entry.exercise.movementVerb,
          equipmentType = entry.exercise.equipmentType,
          primaryMuscles = entry.activeVersion.majorSubregionRatios.primaryMuscles(),
          secondaryMuscles = entry.activeVersion.majorSubregionRatios.secondaryMuscles(),
          reactiveDimension = entry.activeVersion.measurementProfile.reactiveDimension,
          isHidden = entry.exercise.isHidden,
        )
      }

    return AnonymizedTrainingState(
      muscleFreshness = snapshots.associate { it.muscleId to it.freshness },
      muscleNeglectRatios = snapshots.associate { it.muscleId to it.neglectRatio },
      injuredMuscles = recovery.injuredMuscles,
      deloadActive = recovery.isDeloadActive,
      catalogExercises = visibleCatalog,
    )
  }
}
