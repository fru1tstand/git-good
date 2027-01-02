package me.fru1t.gitgood.core.database.store.planning

import me.fru1t.gitgood.core.contracts.library.CatalogFilter
import me.fru1t.gitgood.core.contracts.library.ExerciseListItem
import me.fru1t.gitgood.core.database.entity.ExerciseEntity
import me.fru1t.gitgood.core.database.entity.ExerciseFamilyEntity
import me.fru1t.gitgood.core.database.entity.ExerciseVersionEntity
import me.fru1t.gitgood.core.database.entity.StationPresetEntity
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.StationPreset

internal fun StationPresetEntity.toDomain(): StationPreset = StationPreset(
  id = id,
  name = name,
  pulleyRatio = pulleyRatio,
  baseWeightSi = baseWeightSi,
  stepsByUnit = stepsByUnit,
  equipmentCategory = equipmentCategory,
  supportedEquipmentTypes = supportedEquipmentTypes,
  isHidden = isHidden,
)

internal fun StationPreset.toEntity(): StationPresetEntity = StationPresetEntity(
  id = id,
  name = name,
  pulleyRatio = pulleyRatio,
  baseWeightSi = baseWeightSi,
  stepsByUnit = stepsByUnit,
  equipmentCategory = equipmentCategory,
  supportedEquipmentTypes = supportedEquipmentTypes,
  isHidden = isHidden,
)

internal fun ExerciseFamilyEntity.toDomain(): ExerciseFamily = ExerciseFamily(
  id = id,
  name = name,
  primaryMuscle = primaryMuscle,
  reactiveDimension = reactiveDimension,
  defaultSubRegionShares = defaultSubRegionShares,
)

internal fun ExerciseFamily.toEntity(): ExerciseFamilyEntity = ExerciseFamilyEntity(
  id = id,
  name = name,
  primaryMuscle = primaryMuscle,
  reactiveDimension = reactiveDimension,
  defaultSubRegionShares = defaultSubRegionShares,
)

internal fun ExerciseEntity.toDomain(): Exercise = Exercise(
  uuid = uuid,
  canonicalName = canonicalName,
  catalogSlug = catalogSlug,
  synonyms = synonyms,
  activeVersionId = activeVersionId,
  movementVerb = movementVerb,
  equipmentType = equipmentType,
  defaultLoadMode = defaultLoadMode,
  bodyweightFraction = bodyweightFraction,
  fixtures = fixtures,
  isHidden = isHidden,
  isUserEdited = isUserEdited,
  setupNotes = setupNotes,
  defaultRestSeconds = defaultRestSeconds,
  defaultStationPresetId = defaultStationPresetId,
  createdAtUtc = createdAtUtc,
  preferredSpeedUnit = preferredSpeedUnit,
  defaultImplementCount = defaultImplementCount,
  needsStationDefaultPrompt = needsStationDefaultPrompt,
)

internal fun Exercise.toEntity(): ExerciseEntity = ExerciseEntity(
  uuid = uuid,
  canonicalName = canonicalName,
  catalogSlug = catalogSlug,
  synonyms = synonyms,
  activeVersionId = activeVersionId,
  movementVerb = movementVerb,
  equipmentType = equipmentType,
  defaultLoadMode = defaultLoadMode,
  bodyweightFraction = bodyweightFraction,
  fixtures = fixtures,
  isHidden = isHidden,
  isUserEdited = isUserEdited,
  setupNotes = setupNotes,
  defaultRestSeconds = defaultRestSeconds,
  defaultStationPresetId = defaultStationPresetId,
  createdAtUtc = createdAtUtc,
  preferredSpeedUnit = preferredSpeedUnit,
  defaultImplementCount = defaultImplementCount,
  needsStationDefaultPrompt = needsStationDefaultPrompt,
)

internal fun ExerciseVersionEntity.toDomain(): ExerciseVersion = ExerciseVersion(
  id = id,
  exerciseId = exerciseId,
  versionNum = versionNum,
  majorSubregionRatios = majorSubregionRatios,
  measurementProfile = measurementProfile,
  familyId = familyId,
  systemicCostFactor = systemicCostFactor,
  createdAtUtc = createdAtUtc,
)

internal fun ExerciseVersion.toEntity(): ExerciseVersionEntity = ExerciseVersionEntity(
  id = id,
  exerciseId = exerciseId,
  versionNum = versionNum,
  majorSubregionRatios = majorSubregionRatios,
  measurementProfile = measurementProfile,
  familyId = familyId,
  systemicCostFactor = systemicCostFactor,
  createdAtUtc = createdAtUtc,
)

internal fun resolveActiveVersion(
  exercise: Exercise,
  versions: List<ExerciseVersion>,
): ExerciseVersion? =
  versions.firstOrNull { it.id == exercise.activeVersionId }
    ?: versions.maxByOrNull { it.versionNum }

internal fun matchesCatalogFilter(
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

internal fun matchesDuplicateCandidate(
  exercise: Exercise,
  activeVersion: ExerciseVersion,
  name: String,
  muscleIds: Set<MajorMuscleGroup>,
): Boolean {
  val needle = name.trim().lowercase()
  if (needle.isEmpty()) return false
  val nameMatch = exercise.canonicalName.lowercase().contains(needle) ||
    needle.contains(exercise.canonicalName.lowercase()) ||
    exercise.synonyms.any {
      val syn = it.lowercase()
      syn.contains(needle) || needle.contains(syn)
    }
  val muscleMatch = muscleIds.isEmpty() ||
    activeVersion.majorSubregionRatios.majorWeights.keys.any { it in muscleIds }
  return nameMatch && muscleMatch
}

internal fun List<ExerciseListItem>.sortedForCatalog(): List<ExerciseListItem> =
  sortedWith(
    compareBy<ExerciseListItem> { it.exercise.canonicalName.lowercase() }
      .thenBy { it.exercise.uuid },
  )
