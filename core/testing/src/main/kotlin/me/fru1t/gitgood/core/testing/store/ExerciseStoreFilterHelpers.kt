package me.fru1t.gitgood.core.testing.store

import me.fru1t.gitgood.core.contracts.library.CatalogFilter
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup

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
