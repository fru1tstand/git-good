package me.fru1t.gitgood.engine.prediction

import javax.inject.Inject
import me.fru1t.gitgood.core.contracts.workout.CatalogExerciseInput
import me.fru1t.gitgood.core.contracts.workout.GhostOverloadInput
import me.fru1t.gitgood.core.contracts.workout.GhostOverloadPreview
import me.fru1t.gitgood.core.contracts.workout.LiveAdjustmentChip
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints
import me.fru1t.gitgood.core.contracts.workout.PredictedSetTarget
import me.fru1t.gitgood.core.contracts.workout.PredictionEngine
import me.fru1t.gitgood.core.contracts.workout.QuickAddPill
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.contracts.workout.SwapCandidate
import me.fru1t.gitgood.core.contracts.workout.WorkoutPlanProposal
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Pure JVM stateless [PredictionEngine] implementation delegating to focused collaborators
 * (`TargetPredictor`, `GhostOverloadCalculator`, `QuickAddCalculator`, `LiveAdjustmentEvaluator`,
 * `SwapCandidateScorer`, and `LocalWorkoutPlanner`).
 */
class PredictionEngineImpl internal constructor(
  private val config: XpEconomyConfig,
) : PredictionEngine {

  @Inject
  constructor() : this(XpEconomyConfig.Default)

  private val targetPredictor = TargetPredictor(config)
  private val ghostCalculator = GhostOverloadCalculator(targetPredictor, config)
  private val quickAddCalculator = QuickAddCalculator(targetPredictor, config)
  private val liveAdjustmentEvaluator = LiveAdjustmentEvaluator(config)
  private val swapScorer = SwapCandidateScorer(targetPredictor)
  private val localPlanner = LocalWorkoutPlanner(targetPredictor, config)

  override fun predictSetTargets(
    exercise: Exercise,
    activeVersion: ExerciseVersion,
    pinnedTupleKey: String,
    history: List<CommitSet>,
    exerciseCalibration: ExerciseCalibration?,
    muscleScales: List<ExerciseMuscleScale>,
    muscleStrengthIndices: List<MuscleStrengthIndex>,
    muscleFreshness: Map<MajorMuscleGroup, Double>,
    intraSessionFatigue: Double,
    effortSlider: Int,
    deloadActive: Boolean,
    targetReactiveMin: Int,
    targetReactiveMax: Int,
    stationSnapshot: StationSnapshot?,
    bwEffKg: Double?,
  ): PredictedSetTarget = targetPredictor.predictSetTargets(
    exercise = exercise,
    activeVersion = activeVersion,
    pinnedTupleKey = pinnedTupleKey,
    history = history,
    exerciseCalibration = exerciseCalibration,
    muscleScales = muscleScales,
    muscleStrengthIndices = muscleStrengthIndices,
    muscleFreshness = muscleFreshness,
    intraSessionFatigue = intraSessionFatigue,
    effortSlider = effortSlider,
    deloadActive = deloadActive,
    targetReactiveMin = targetReactiveMin,
    targetReactiveMax = targetReactiveMax,
    stationSnapshot = stationSnapshot,
    bwEffKg = bwEffKg,
  )

  override fun evaluateLiveAdjustment(
    completedWorkingSet: DraftSet,
    remainingPlannedSets: List<DraftSet>,
    exercise: Exercise,
    activeVersion: ExerciseVersion,
    exerciseCalibration: ExerciseCalibration?,
    effortSlider: Int,
    bwEffKg: Double?,
  ): Map<String, LiveAdjustmentChip> = liveAdjustmentEvaluator.evaluateLiveAdjustment(
    completedWorkingSet = completedWorkingSet,
    remainingPlannedSets = remainingPlannedSets,
    exercise = exercise,
    activeVersion = activeVersion,
    exerciseCalibration = exerciseCalibration,
    effortSlider = effortSlider,
    bwEffKg = bwEffKg,
  )

  override fun computeGhostOverload(
    input: GhostOverloadInput,
    exercise: Exercise,
    activeVersion: ExerciseVersion,
    history: List<CommitSet>,
    todayCompletedSets: List<DraftSet>,
    exerciseCalibration: ExerciseCalibration?,
    muscleScales: List<ExerciseMuscleScale>,
    muscleStrengthIndices: List<MuscleStrengthIndex>,
    intraSessionFatigue: Double,
    deloadActive: Boolean,
    bwEffKg: Double?,
  ): GhostOverloadPreview = ghostCalculator.computeGhostOverload(
    input = input,
    exercise = exercise,
    activeVersion = activeVersion,
    history = history,
    todayCompletedSets = todayCompletedSets,
    exerciseCalibration = exerciseCalibration,
    muscleScales = muscleScales,
    muscleStrengthIndices = muscleStrengthIndices,
    intraSessionFatigue = intraSessionFatigue,
    deloadActive = deloadActive,
    bwEffKg = bwEffKg,
  )

  override fun computeQuickAddSets(
    pillType: QuickAddPillType,
    exercise: Exercise,
    activeVersion: ExerciseVersion,
    pinnedTupleKey: String,
    history: List<CommitSet>,
    todaySets: List<DraftSet>,
    exerciseCalibration: ExerciseCalibration?,
    muscleScales: List<ExerciseMuscleScale>,
    muscleStrengthIndices: List<MuscleStrengthIndex>,
    muscleFreshness: Map<MajorMuscleGroup, Double>,
    intraSessionFatigue: Double,
    effortSlider: Int,
    isFirstExerciseOfFreshMajorMuscle: Boolean,
    deloadActive: Boolean,
    stationSnapshot: StationSnapshot,
    bwEffKg: Double?,
  ): QuickAddPill = quickAddCalculator.computeQuickAddSets(
    pillType = pillType,
    exercise = exercise,
    activeVersion = activeVersion,
    pinnedTupleKey = pinnedTupleKey,
    history = history,
    todaySets = todaySets,
    exerciseCalibration = exerciseCalibration,
    muscleScales = muscleScales,
    muscleStrengthIndices = muscleStrengthIndices,
    muscleFreshness = muscleFreshness,
    intraSessionFatigue = intraSessionFatigue,
    effortSlider = effortSlider,
    isFirstExerciseOfFreshMajorMuscle = isFirstExerciseOfFreshMajorMuscle,
    deloadActive = deloadActive,
    stationSnapshot = stationSnapshot,
    bwEffKg = bwEffKg,
  )

  override fun scoreSwapCandidates(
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
  ): List<SwapCandidate> = swapScorer.scoreSwapCandidates(
    sourceExercise = sourceExercise,
    sourceVersion = sourceVersion,
    candidates = candidates,
    activeInjuredMuscles = activeInjuredMuscles,
    activeInjuredExercises = activeInjuredExercises,
    candidateHistories = candidateHistories,
    candidateCalibrations = candidateCalibrations,
    muscleScales = muscleScales,
    muscleStrengthIndices = muscleStrengthIndices,
    familiesById = familiesById,
    effortSlider = effortSlider,
    deloadActive = deloadActive,
    bwEffKg = bwEffKg,
  )

  override fun generateLocalWorkoutPlan(
    constraints: PlannerConstraints,
    catalog: List<CatalogExerciseInput>,
    muscleFreshness: Map<MajorMuscleGroup, Double>,
    muscleNeglectRatios: Map<MajorMuscleGroup, Double>,
    injuredMuscles: Set<MajorMuscleGroup>,
    injuredExercises: Set<String>,
    deloadActive: Boolean,
    defaultRestSeconds: Int,
    historiesByExercise: Map<String, List<CommitSet>>,
    calibrationsByExercise: Map<String, ExerciseCalibration>,
    muscleStrengthIndices: List<MuscleStrengthIndex>,
    bwEffKg: Double?,
  ): WorkoutPlanProposal = localPlanner.generateLocalWorkoutPlan(
    constraints = constraints,
    catalog = catalog,
    muscleFreshness = muscleFreshness,
    muscleNeglectRatios = muscleNeglectRatios,
    injuredMuscles = injuredMuscles,
    injuredExercises = injuredExercises,
    deloadActive = deloadActive,
    defaultRestSeconds = defaultRestSeconds,
    historiesByExercise = historiesByExercise,
    calibrationsByExercise = calibrationsByExercise,
    muscleStrengthIndices = muscleStrengthIndices,
    bwEffKg = bwEffKg,
  )
}
