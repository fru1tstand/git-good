package me.fru1t.gitgood.engine.prediction

import me.fru1t.gitgood.core.contracts.workout.CatalogExerciseInput
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion

/**
 * Deterministic injury- and visibility-aware resolvers for `TemplateItemType.MUSCLE_SLOT`,
 * `TemplateItemType.FAMILY_SLOT`, and local plan exercise selection.
 */
internal object SlotResolverHelpers {
  private const val MIN_DURATION_MINUTES: Int = 5
  private const val DURATION_TOLERANCE_SECONDS: Int = 120
  private const val MAX_PLANNED_EXERCISES: Int = 8
  private const val MAX_MUSCLE_PASSES: Int = 3

  fun resolveMuscleSlot(
    slotMajorMuscleId: MajorMuscleGroup,
    slotSubRegionId: MuscleSubRegion?,
    slotMovementVerb: MovementVerb?,
    catalog: List<CatalogExerciseInput>,
    injuredMuscles: Set<MajorMuscleGroup>,
    injuredExercises: Set<String>,
    alreadySelectedExerciseIds: Set<String>,
    catalogScope: CatalogScope,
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
        .thenBy { it.exercise.isHidden }
        .thenBy { it.exercise.canonicalName }
        .thenBy { it.exercise.uuid },
    ).first()
  }

  fun resolveFamilySlot(
    slotFamilyId: String,
    catalog: List<CatalogExerciseInput>,
    injuredMuscles: Set<MajorMuscleGroup>,
    injuredExercises: Set<String>,
    alreadySelectedExerciseIds: Set<String>,
    catalogScope: CatalogScope,
    preferredEquipment: Set<EquipmentType>,
  ): CatalogExerciseInput? {
    val eligible = catalog.filter { entry ->
      val id = entry.exercise.uuid
      val visibleOk = catalogScope == CatalogScope.FULL_CATALOG_AND_WEB || !entry.exercise.isHidden
      val noInjury = id !in injuredExercises &&
        entry.activeVersion.majorSubregionRatios.majorWeights.keys.none { it in injuredMuscles }
      visibleOk && noInjury && entry.activeVersion.familyId == slotFamilyId
    }
    if (eligible.isEmpty()) return null

    return eligible.sortedWith(
      compareByDescending<CatalogExerciseInput> { it.exercise.uuid !in alreadySelectedExerciseIds }
        .thenByDescending { preferredEquipment.isEmpty() || it.exercise.equipmentType in preferredEquipment }
        .thenBy { it.exercise.isHidden }
        .thenBy { it.exercise.canonicalName }
        .thenBy { it.exercise.uuid },
    ).first()
  }

  fun selectPlanExercises(
    constraints: PlannerConstraints,
    lockedEntries: List<CatalogExerciseInput>,
    selectableCatalog: List<CatalogExerciseInput>,
    rankedMuscles: List<MajorMuscleGroup>,
    targetSetsPerExercise: Int,
    defaultRestSeconds: Int,
    historiesByExercise: Map<String, List<CommitSet>>,
  ): List<CatalogExerciseInput> {
    val chosen = mutableListOf<CatalogExerciseInput>()
    val chosenIds = LinkedHashSet<String>()
    val usedFamilies = LinkedHashSet<String>()
    var cumulativeSeconds = 0

    for (locked in lockedEntries) {
      chosen.add(locked)
      chosenIds.add(locked.exercise.uuid)
      usedFamilies.add(locked.activeVersion.familyId)
      val restSec = locked.exercise.defaultRestSeconds ?: defaultRestSeconds
      cumulativeSeconds += LocalWorkoutPlanner.itemDurationSeconds(
        targetSetCount = targetSetsPerExercise,
        warmupSetCount = 0,
        restSeconds = restSec,
      )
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
        val additionalSec = LocalWorkoutPlanner.itemDurationSeconds(
          targetSetCount = targetSetsPerExercise,
          warmupSetCount = 0,
          restSeconds = restSec,
        )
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

    if (chosen.isEmpty() && selectableCatalog.isNotEmpty()) {
      val fallback = rankedMuscles.firstNotNullOfOrNull { m ->
        selectBestExerciseForMuscle(m, selectableCatalog, chosenIds, usedFamilies, historiesByExercise)
      } ?: selectableCatalog.sortedWith(compareBy({ it.exercise.canonicalName }, { it.exercise.uuid })).first()
      chosen.add(fallback)
    }
    return chosen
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
}
