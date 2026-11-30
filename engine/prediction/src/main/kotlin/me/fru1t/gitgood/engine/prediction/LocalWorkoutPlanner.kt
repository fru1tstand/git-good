package me.fru1t.gitgood.engine.prediction

import kotlin.math.max
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.CatalogExerciseInput
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.contracts.workout.PlannedExerciseItem
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints
import me.fru1t.gitgood.core.contracts.workout.WorkoutPlanProposal
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Neglect- and Freshness-driven Local Deterministic Workout Planner and Muscle Slot resolver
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

    val baseSets = DEFAULT_WORKING_SETS
    val targetSetsPerExercise = if (deloadActive) {
      max(1, (baseSets * (1.0 - config.deloadSetReductionFraction)).roundToInt())
    } else {
      baseSets
    }

    val candidateMuscles = (constraints.targetMuscles.ifEmpty { MajorMuscleGroup.entries.toSet() })
      .filter { it !in injuredMuscles }
    val rankedMuscles = rankMusclesByNeglectAndFreshness(
      muscles = candidateMuscles,
      muscleFreshness = muscleFreshness,
      muscleNeglectRatios = muscleNeglectRatios,
    )

    val chosen = mutableListOf<CatalogExerciseInput>()
    val chosenIds = LinkedHashSet<String>()
    val usedFamilies = LinkedHashSet<String>()
    var cumulativeSeconds = 0

    for (locked in lockedEntries) {
      chosen.add(locked)
      chosenIds.add(locked.exercise.uuid)
      usedFamilies.add(locked.activeVersion.familyId)
      val restSec = locked.exercise.defaultRestSeconds ?: defaultRestSeconds
      cumulativeSeconds += itemDurationSeconds(targetSetsPerExercise, warmupSetCount = 0, restSeconds = restSec)
    }

    val targetBudgetSeconds = constraints.targetDurationMinutes.coerceAtLeast(MIN_DURATION_MINUTES) * 60
    var pass = 0
    while (cumulativeSeconds < targetBudgetSeconds && chosen.size < MAX_PLANNED_EXERCISES && rankedMuscles.isNotEmpty()) {
      var addedInPass = false
      for (muscle in rankedMuscles) {
        if (chosen.size >= MAX_PLANNED_EXERCISES) break
        if (chosen.isNotEmpty() && cumulativeSeconds >= targetBudgetSeconds) break

        val pick = selectBestExerciseForMuscle(
          muscle = muscle,
          candidates = selectableCatalog,
          chosenIds = chosenIds,
          usedFamilies = usedFamilies,
          historiesByExercise = historiesByExercise,
        ) ?: continue

        val restSec = pick.exercise.defaultRestSeconds ?: defaultRestSeconds
        val additionalSec = itemDurationSeconds(targetSetsPerExercise, warmupSetCount = 0, restSeconds = restSec)
        if (chosen.isNotEmpty() && cumulativeSeconds + additionalSec > targetBudgetSeconds + DURATION_TOLERANCE_SECONDS) {
          continue
        }

        chosen.add(pick)
        chosenIds.add(pick.exercise.uuid)
        usedFamilies.add(pick.activeVersion.familyId)
        cumulativeSeconds += additionalSec
        addedInPass = true
      }
      pass++
      if (!addedInPass || pass >= MAX_MUSCLE_PASSES) break
    }

    // Guarantee at least 1 exercise if any eligible exercise exists and budget was tight
    if (chosen.isEmpty() && selectableCatalog.isNotEmpty()) {
      val fallback = rankedMuscles.firstNotNullOfOrNull { m ->
        selectBestExerciseForMuscle(m, selectableCatalog, chosenIds, usedFamilies, historiesByExercise)
      } ?: selectableCatalog.sortedWith(compareBy({ it.exercise.canonicalName }, { it.exercise.uuid })).first()
      chosen.add(fallback)
    }

    val cumulativeStimulusByMuscle = LinkedHashMap<MajorMuscleGroup, Double>()
    val plannedItems = chosen.map { entry ->
      val primaries = entry.activeVersion.majorSubregionRatios.primaryMuscles()
      val priorStimulus = primaries.maxOfOrNull { cumulativeStimulusByMuscle[it] ?: 0.0 } ?: 0.0
      val fatigueFactor = PredictionMath.computeIntraSessionFatigue(priorStimulus, config)
      val restSec = entry.exercise.defaultRestSeconds ?: defaultRestSeconds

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
        targetReactiveMin = DEFAULT_GOAL_MIN,
        targetReactiveMax = DEFAULT_GOAL_MAX,
        stationSnapshot = null,
        bwEffKg = null,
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
        reactiveGoalMin = DEFAULT_GOAL_MIN,
        reactiveGoalMax = DEFAULT_GOAL_MAX,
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

  private fun selectBestExerciseForMuscle(
    muscle: MajorMuscleGroup,
    candidates: List<CatalogExerciseInput>,
    chosenIds: Set<String>,
    usedFamilies: Set<String>,
    historiesByExercise: Map<String, List<CommitSet>>,
  ): CatalogExerciseInput? {
    val matching = candidates.filter { entry ->
      entry.exercise.uuid !in chosenIds &&
        muscle in entry.activeVersion.majorSubregionRatios.primaryMuscles()
    }
    if (matching.isEmpty()) return null

    return matching.sortedWith(
      compareByDescending<CatalogExerciseInput> { it.activeVersion.familyId !in usedFamilies }
        .thenByDescending { (historiesByExercise[it.exercise.uuid]?.size ?: 0) > 0 }
        .thenByDescending { it.exercise.movementVerb == MovementVerb.COMPOUND }
        .thenBy { it.exercise.isHidden }
        .thenBy { it.exercise.canonicalName }
        .thenBy { it.exercise.uuid },
    ).first()
  }

  companion object {
    private const val SECONDS_PER_SET: Int = 45
    private const val TRANSITION_SECONDS_PER_EXERCISE: Int = 120
    private const val DEFAULT_WORKING_SETS: Int = 3
    private const val DEFAULT_GOAL_MIN: Int = 8
    private const val DEFAULT_GOAL_MAX: Int = 12
    private const val MIN_DURATION_MINUTES: Int = 5
    private const val DURATION_TOLERANCE_SECONDS: Int = 120
    private const val MAX_PLANNED_EXERCISES: Int = 8
    private const val MAX_MUSCLE_PASSES: Int = 3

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

    /**
     * Neglect- and sub-region-aware deterministic resolver for `TemplateItemType.MUSCLE_SLOT`.
     */
    fun resolveMuscleSlot(
      slotMajorMuscleId: MajorMuscleGroup,
      slotSubRegionId: MuscleSubRegion? = null,
      slotMovementVerb: MovementVerb? = null,
      catalog: List<CatalogExerciseInput>,
      injuredMuscles: Set<MajorMuscleGroup> = emptySet(),
      injuredExercises: Set<String> = emptySet(),
      alreadySelectedExerciseIds: Set<String> = emptySet(),
      catalogScope: CatalogScope = CatalogScope.ENABLED_ONLY,
    ): CatalogExerciseInput? {
      val eligible = catalog.filter { entry ->
        val id = entry.exercise.uuid
        val visibleOk = catalogScope == CatalogScope.FULL_CATALOG_AND_WEB || !entry.exercise.isHidden
        val noInjury = id !in injuredExercises &&
          entry.activeVersion.majorSubregionRatios.majorWeights.keys.none { it in injuredMuscles }
        val hitsMuscle = slotMajorMuscleId in entry.activeVersion.majorSubregionRatios.majorWeights.keys
        visibleOk && noInjury && hitsMuscle
      }
      if (eligible.isEmpty()) return null

      return eligible.sortedWith(
        compareByDescending<CatalogExerciseInput> { it.exercise.uuid !in alreadySelectedExerciseIds }
          .thenByDescending { slotMajorMuscleId in it.activeVersion.majorSubregionRatios.primaryMuscles() }
          .thenByDescending { slotMovementVerb == null || it.exercise.movementVerb == slotMovementVerb }
          .thenByDescending { entry ->
            if (slotSubRegionId == null) {
              0.0
            } else {
              entry.activeVersion.majorSubregionRatios
                .effectiveSubRegionShares(slotMajorMuscleId)[slotSubRegionId] ?: 0.0
            }
          }
          .thenBy { it.exercise.canonicalName }
          .thenBy { it.exercise.uuid },
      ).first()
    }
  }
}
