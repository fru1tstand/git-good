package me.fru1t.gitgood.engine.prediction

import kotlin.math.max
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.CatalogExerciseInput
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.contracts.workout.PlannedExerciseItem
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints
import me.fru1t.gitgood.core.contracts.workout.WorkoutPlanProposal
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Neglect- and Freshness-driven Local Deterministic Workout Planner and Slot resolver
 * (`PRD.md` §3 CUJ 3). Operates 100% offline with zero randomness.
 */
class LocalWorkoutPlanner internal constructor(
  private val targetPredictor: TargetPredictor,
  private val config: XpEconomyConfig = XpEconomyConfig.Default,
) {
  constructor() : this(TargetPredictor(XpEconomyConfig.Default), XpEconomyConfig.Default)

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
  ): WorkoutPlanProposal {
    val nonInjuredCatalog = catalog.filter { entry ->
      val id = entry.exercise.uuid
      id !in injuredExercises &&
        id !in constraints.excludedExerciseIds &&
        entry.activeVersion.majorSubregionRatios.majorWeights.keys.none { it in injuredMuscles }
    }

    val lockedEntries = nonInjuredCatalog
      .filter { it.exercise.uuid in constraints.lockedExerciseIds }
      .sortedBy { it.exercise.uuid }

    val selectableCatalog = nonInjuredCatalog.filter { entry ->
      val visibleOk = constraints.catalogScope == CatalogScope.FULL_CATALOG_AND_WEB || !entry.exercise.isHidden
      val equipOk = constraints.availableEquipment.isEmpty() ||
        entry.exercise.equipmentType in constraints.availableEquipment
      visibleOk && equipOk && entry.exercise.uuid !in constraints.lockedExerciseIds
    }

    val targetSetsPerExercise = if (deloadActive) {
      max(1, (DEFAULT_WORKING_SETS * (1.0 - config.deloadSetReductionFraction)).roundToInt())
    } else {
      DEFAULT_WORKING_SETS
    }

    val candidateMuscles = (constraints.targetMuscles.ifEmpty { MajorMuscleGroup.entries.toSet() })
      .filter { it !in injuredMuscles }
    val rankedMuscles = rankMusclesByNeglectAndFreshness(
      muscles = candidateMuscles,
      muscleFreshness = muscleFreshness,
      muscleNeglectRatios = muscleNeglectRatios,
    )

    val chosen = SlotResolverHelpers.selectPlanExercises(
      constraints = constraints,
      lockedEntries = lockedEntries,
      selectableCatalog = selectableCatalog,
      rankedMuscles = rankedMuscles,
      targetSetsPerExercise = targetSetsPerExercise,
      defaultRestSeconds = defaultRestSeconds,
      historiesByExercise = historiesByExercise,
    )

    val cumulativeStimulusByMuscle = LinkedHashMap<MajorMuscleGroup, Double>()
    val plannedItems = chosen.map { entry ->
      val primaries = entry.activeVersion.majorSubregionRatios.primaryMuscles()
      val priorStimulus = primaries.maxOfOrNull { cumulativeStimulusByMuscle[it] ?: 0.0 } ?: 0.0
      val fatigueFactor = PredictionMath.computeIntraSessionFatigue(priorStimulus, config)
      val restSec = entry.exercise.defaultRestSeconds ?: defaultRestSeconds
      val (goalMin, goalMax) = PredictionMath.defaultReactiveRange(entry.activeVersion.measurementProfile)

      val prediction = targetPredictor.predictSetTargets(
        exercise = entry.exercise,
        activeVersion = entry.activeVersion,
        pinnedTupleKey = "",
        history = historiesByExercise[entry.exercise.uuid].orEmpty(),
        exerciseCalibration = calibrationsByExercise[entry.exercise.uuid],
        muscleScales = emptyList(),
        muscleStrengthIndices = muscleStrengthIndices,
        muscleFreshness = muscleFreshness,
        intraSessionFatigue = fatigueFactor,
        effortSlider = constraints.effortSlider,
        deloadActive = deloadActive,
        targetReactiveMin = goalMin,
        targetReactiveMax = goalMax,
        stationSnapshot = null,
        bwEffKg = bwEffKg,
      )

      for ((muscle, weight) in entry.activeVersion.majorSubregionRatios.majorWeights) {
        cumulativeStimulusByMuscle[muscle] =
          (cumulativeStimulusByMuscle[muscle] ?: 0.0) + targetSetsPerExercise * weight
      }

      PlannedExerciseItem(
        exerciseId = entry.exercise.uuid,
        exerciseVersionId = entry.activeVersion.id,
        canonicalName = entry.exercise.canonicalName,
        targetSetCount = targetSetsPerExercise,
        warmupSetCount = 0,
        reactiveGoalMin = goalMin,
        reactiveGoalMax = goalMax,
        restSeconds = restSec,
        predictedAnchor = prediction.predictedAnchor,
        predictedReactive = prediction.predictedReactive,
        predictionTier = prediction.predictionTier,
        rationale = prediction.rationale,
      )
    }

    val targetedMuscles = chosen
      .flatMap { it.activeVersion.majorSubregionRatios.primaryMuscles() }
      .toSet()

    val durationMinutes = estimateDurationMinutes(plannedItems)
    val title = if (deloadActive) "Deload Recovery Plan" else "Neglect & Freshness Plan"
    val topMuscleNames = rankedMuscles.take(3).joinToString(", ") { it.name }
    val rationale = buildString {
      append("Prioritized by Neglect (A_m/C_m) & Freshness (C_m - A_m)")
      if (topMuscleNames.isNotEmpty()) append(": $topMuscleNames")
      if (deloadActive) append(" · Deload −40% sets / −10% anchor")
    }

    return WorkoutPlanProposal(
      title = title,
      estimatedDurationMinutes = durationMinutes,
      exercises = plannedItems,
      targetedMuscles = targetedMuscles,
      rationale = rationale,
      isOfflineDeterministic = true,
    )
  }

  companion object {
    private const val SECONDS_PER_SET: Int = 45
    private const val TRANSITION_SECONDS_PER_EXERCISE: Int = 120
    private const val DEFAULT_WORKING_SETS: Int = 3

    /** Exact duration formula (`PRD.md` §3 CUJ 3): `Σ(sets × 45s) + Σ(rest) + 2 min/ex`. */
    fun itemDurationSeconds(targetSetCount: Int, warmupSetCount: Int, restSeconds: Int): Int {
      val totalSets = max(0, targetSetCount) + max(0, warmupSetCount)
      val restIntervals = max(0, targetSetCount - 1)
      return totalSets * SECONDS_PER_SET + restIntervals * max(0, restSeconds) + TRANSITION_SECONDS_PER_EXERCISE
    }

    /** Estimates total workout duration in minutes using `Σ(sets × 45s) + Σ(rest) + 2 min/ex`. */
    fun estimateDurationMinutes(items: List<PlannedExerciseItem>): Int {
      if (items.isEmpty()) return 0
      val totalSeconds = items.sumOf { itemDurationSeconds(it.targetSetCount, it.warmupSetCount, it.restSeconds) }
      return max(1, (totalSeconds / 60.0).roundToInt())
    }

    /** Ranks muscles by lowest Neglect (`A_m / C_m`) and highest Freshness (`C_m - A_m`). */
    fun rankMusclesByNeglectAndFreshness(
      muscles: List<MajorMuscleGroup>,
      muscleFreshness: Map<MajorMuscleGroup, Double>,
      muscleNeglectRatios: Map<MajorMuscleGroup, Double>,
    ): List<MajorMuscleGroup> = muscles.sortedWith(
      compareByDescending<MajorMuscleGroup> { muscle ->
        val neglect = (muscleNeglectRatios[muscle] ?: 1.0).coerceIn(0.0, 2.0)
        val freshness = muscleFreshness[muscle] ?: 0.0
        (1.0 - neglect) * 2.0 + freshness
      }.thenBy { it.ordinal },
    )

    /** Neglect- and sub-region-aware deterministic resolver for `TemplateItemType.MUSCLE_SLOT`. */
    fun resolveMuscleSlot(
      slotMajorMuscleId: MajorMuscleGroup,
      slotSubRegionId: MuscleSubRegion? = null,
      slotMovementVerb: MovementVerb? = null,
      catalog: List<CatalogExerciseInput>,
      injuredMuscles: Set<MajorMuscleGroup> = emptySet(),
      injuredExercises: Set<String> = emptySet(),
      alreadySelectedExerciseIds: Set<String> = emptySet(),
      catalogScope: CatalogScope = CatalogScope.ENABLED_ONLY,
    ): CatalogExerciseInput? = SlotResolverHelpers.resolveMuscleSlot(
      slotMajorMuscleId = slotMajorMuscleId,
      slotSubRegionId = slotSubRegionId,
      slotMovementVerb = slotMovementVerb,
      catalog = catalog,
      injuredMuscles = injuredMuscles,
      injuredExercises = injuredExercises,
      alreadySelectedExerciseIds = alreadySelectedExerciseIds,
      catalogScope = catalogScope,
    )

    /** Deterministic resolver for `TemplateItemType.FAMILY_SLOT` filtering hidden exercises by default. */
    fun resolveFamilySlot(
      slotFamilyId: String,
      catalog: List<CatalogExerciseInput>,
      injuredMuscles: Set<MajorMuscleGroup> = emptySet(),
      injuredExercises: Set<String> = emptySet(),
      alreadySelectedExerciseIds: Set<String> = emptySet(),
      catalogScope: CatalogScope = CatalogScope.ENABLED_ONLY,
      preferredEquipment: Set<EquipmentType> = emptySet(),
    ): CatalogExerciseInput? = SlotResolverHelpers.resolveFamilySlot(
      slotFamilyId = slotFamilyId,
      catalog = catalog,
      injuredMuscles = injuredMuscles,
      injuredExercises = injuredExercises,
      alreadySelectedExerciseIds = alreadySelectedExerciseIds,
      catalogScope = catalogScope,
      preferredEquipment = preferredEquipment,
    )
  }
}
