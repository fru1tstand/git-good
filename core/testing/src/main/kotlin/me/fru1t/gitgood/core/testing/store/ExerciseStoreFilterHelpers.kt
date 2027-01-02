package me.fru1t.gitgood.core.testing.store

import me.fru1t.gitgood.core.contracts.library.CatalogFilter
import me.fru1t.gitgood.core.contracts.library.StationPresetUsage
import me.fru1t.gitgood.core.contracts.library.StationTemplateRef
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SoftConsolidationDismissal
import me.fru1t.gitgood.core.model.StationPreset

internal data class FakeExerciseStoreSnapshot(
  val exercises: Map<String, Exercise>,
  val versions: Map<String, List<ExerciseVersion>>,
  val families: Map<String, ExerciseFamily>,
  val presets: Map<String, StationPreset>,
  val dismissals: List<SoftConsolidationDismissal>,
  val commitCountsByExercise: Map<String, Int>,
  val commitCountsByVersion: Map<String, Int>,
  val templateRefsByExercise: Map<String, List<String>>,
  val migratedReferences: List<MigratedExerciseReference>,
  val stationLoggedSetCounts: Map<String, Int>,
  val stationTemplateRefs: Map<String, List<StationTemplateRef>>,
  val familyCounter: Int,
)

internal fun exerciseMatchesCatalogFilter(
  exercise: Exercise,
  activeVersion: ExerciseVersion,
  filter: CatalogFilter,
): Boolean {
  if (!filter.showHidden && exercise.isHidden) return false
  if (filter.movementVerb != null && exercise.movementVerb != filter.movementVerb) return false
  if (filter.equipmentType != null && exercise.equipmentType != filter.equipmentType) return false
  if (filter.familyId != null && activeVersion.familyId != filter.familyId) return false
  if (filter.muscleId != null &&
    filter.muscleId !in activeVersion.majorSubregionRatios.majorWeights.keys
  ) {
    return false
  }
  val q = filter.query.trim().lowercase()
  if (q.isNotEmpty()) {
    val matchesQuery = exercise.canonicalName.lowercase().contains(q) ||
      exercise.synonyms.any { it.lowercase().contains(q) }
    if (!matchesQuery) return false
  }
  return true
}

internal fun exerciseMatchesDuplicateCandidate(
  exercise: Exercise,
  activeVersion: ExerciseVersion,
  name: String,
  muscleIds: Set<MajorMuscleGroup>,
): Boolean {
  val needle = name.trim().lowercase()
  val nameMatch = needle.isNotEmpty() && (
    exercise.canonicalName.lowercase().contains(needle) ||
      needle.contains(exercise.canonicalName.lowercase()) ||
      exercise.synonyms.any { it.lowercase().contains(needle) || needle.contains(it.lowercase()) }
    )
  val muscleMatch = muscleIds.isEmpty() ||
    activeVersion.majorSubregionRatios.majorWeights.keys.any { it in muscleIds }
  return nameMatch && muscleMatch
}

internal fun computeStationPresetUsage(
  presetId: String,
  exercises: Collection<Exercise>,
  loggedSetCounts: Map<String, Int>,
  templateRefs: Map<String, List<StationTemplateRef>>,
): StationPresetUsage {
  val matchingExercises = exercises
    .filter { it.defaultStationPresetId == presetId }
    .sortedBy { it.canonicalName.lowercase() }
  return StationPresetUsage(
    presetId = presetId,
    loggedSetCount = loggedSetCounts[presetId] ?: 0,
    defaultExerciseIds = matchingExercises.map { it.uuid },
    defaultExerciseNames = matchingExercises.map { it.canonicalName },
    templateOverrideRefs = templateRefs[presetId].orEmpty(),
  )
}

internal fun clearExerciseStationDefaults(
  exercises: Map<String, Exercise>,
  presetId: String,
): Map<String, Exercise> = exercises.mapValues { (_, ex) ->
  if (ex.defaultStationPresetId == presetId) {
    ex.copy(defaultStationPresetId = null, needsStationDefaultPrompt = true)
  } else {
    ex
  }
}
