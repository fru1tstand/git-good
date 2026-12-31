package me.fru1t.gitgood.core.contracts.workout

import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.StationSnapshot

/**
 * Pure stateless prediction, overload, quick-add, smart-swap, and local workout planning engine
 * (`:engine:prediction`). Never performs persistence or network I/O.
 */
interface PredictionEngine {
  fun predictSetTargets(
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
    targetReactiveMin: Int = 8,
    targetReactiveMax: Int = 12,
    stationSnapshot: StationSnapshot? = null,
    bwEffKg: Double? = null,
  ): PredictedSetTarget

  fun evaluateLiveAdjustment(
    completedWorkingSet: DraftSet,
    remainingPlannedSets: List<DraftSet>,
    exercise: Exercise,
    activeVersion: ExerciseVersion,
    exerciseCalibration: ExerciseCalibration? = null,
    effortSlider: Int = EffortLevelSpec.DEFAULT,
    bwEffKg: Double? = null,
  ): Map<String, LiveAdjustmentChip>

  fun computeGhostOverload(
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
    bwEffKg: Double? = null,
  ): GhostOverloadPreview

  fun computeQuickAddSets(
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
    bwEffKg: Double? = null,
  ): QuickAddPill

  fun scoreSwapCandidates(
    sourceExercise: Exercise,
    sourceVersion: ExerciseVersion,
    candidates: List<CatalogExerciseInput>,
    activeInjuredMuscles: Set<MajorMuscleGroup>,
    activeInjuredExercises: Set<String>,
    candidateHistories: Map<String, List<CommitSet>> = emptyMap(),
    candidateCalibrations: Map<String, ExerciseCalibration> = emptyMap(),
    muscleScales: List<ExerciseMuscleScale> = emptyList(),
    muscleStrengthIndices: List<MuscleStrengthIndex> = emptyList(),
    familiesById: Map<String, ExerciseFamily> = emptyMap(),
    effortSlider: Int = EffortLevelSpec.DEFAULT,
    deloadActive: Boolean = false,
    bwEffKg: Double? = null,
  ): List<SwapCandidate>

  fun generateLocalWorkoutPlan(
    constraints: PlannerConstraints,
    catalog: List<CatalogExerciseInput>,
    muscleFreshness: Map<MajorMuscleGroup, Double>,
    muscleNeglectRatios: Map<MajorMuscleGroup, Double>,
    injuredMuscles: Set<MajorMuscleGroup>,
    injuredExercises: Set<String>,
    deloadActive: Boolean,
    defaultRestSeconds: Int = 120,
    historiesByExercise: Map<String, List<CommitSet>> = emptyMap(),
    calibrationsByExercise: Map<String, ExerciseCalibration> = emptyMap(),
    muscleStrengthIndices: List<MuscleStrengthIndex> = emptyList(),
    bwEffKg: Double? = null,
  ): WorkoutPlanProposal
}
