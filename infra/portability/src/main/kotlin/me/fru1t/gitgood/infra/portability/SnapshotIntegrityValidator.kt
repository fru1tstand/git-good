package me.fru1t.gitgood.infra.portability

import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.settings.FullDataSnapshot
import me.fru1t.gitgood.core.model.DraftExercise
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.TemplateItemType

/**
 * Validates primary-key uniqueness and foreign-key referential integrity across a decoded
 * [FullDataSnapshot] prior to touching Room persistence.
 */
internal object SnapshotIntegrityValidator {

  fun validate(snapshot: FullDataSnapshot): AppResult<Unit> {
    val error = validateInternal(snapshot)
    return if (error == null) AppResult.Ok(Unit) else AppResult.Err(AppError.SchemaInvalid(error))
  }

  private fun validateInternal(snapshot: FullDataSnapshot): String? {
    val familyIds = collectUniqueIds(snapshot.exerciseFamilies.map { it.id })
      ?: return "Duplicate or blank ExerciseFamily.id."
    val presetIds = collectUniqueIds(snapshot.stationPresets.map { it.id })
      ?: return "Duplicate or blank StationPreset.id."
    val exerciseIds = collectUniqueIds(snapshot.exercises.map { it.uuid })
      ?: return "Duplicate or blank Exercise.uuid."
    val versionById = validateVersions(snapshot, exerciseIds, familyIds)
      ?: return "Invalid ExerciseVersion reference or duplicate version id/number."

    validateExercises(snapshot, presetIds, versionById)?.let { return it }
    val templateIds = collectUniqueIds(snapshot.workoutTemplates.map { it.id })
      ?: return "Duplicate or blank WorkoutTemplate.id."
    validatePlanning(snapshot, exerciseIds, templateIds, familyIds)?.let { return it }
    validateDraft(snapshot, exerciseIds, versionById)?.let { return it }
    return SnapshotHistoryIntegrityValidator.validate(snapshot, exerciseIds, versionById, templateIds)
  }

  private fun validateVersions(
    snapshot: FullDataSnapshot,
    exerciseIds: Set<String>,
    familyIds: Set<String>,
  ): Map<String, ExerciseVersion>? {
    val byId = HashMap<String, ExerciseVersion>(snapshot.exerciseVersions.size)
    val exerciseVersionPairs = HashSet<Pair<String, Int>>(snapshot.exerciseVersions.size)
    for (version in snapshot.exerciseVersions) {
      if (version.id.isBlank() || byId.put(version.id, version) != null) return null
      if (version.exerciseId !in exerciseIds) return null
      if (version.familyId !in familyIds) return null
      if (!exerciseVersionPairs.add(version.exerciseId to version.versionNum)) return null
    }
    return byId
  }

  private fun validateExercises(
    snapshot: FullDataSnapshot,
    presetIds: Set<String>,
    versionById: Map<String, ExerciseVersion>,
  ): String? {
    val exerciseIds = HashSet<String>(snapshot.exercises.size)
    for (exercise in snapshot.exercises) {
      exerciseIds.add(exercise.uuid)
      val presetId = exercise.defaultStationPresetId
      if (presetId != null && presetId !in presetIds) {
        return "Exercise '${exercise.uuid}' references missing StationPreset '$presetId'."
      }
      if (!exercise.bodyweightFraction.isFinite() || exercise.bodyweightFraction < 0.0) {
        return "Exercise '${exercise.uuid}' has invalid bodyweightFraction ${exercise.bodyweightFraction}."
      }
      if (exercise.defaultImplementCount !in 1..2) {
        return "Exercise '${exercise.uuid}' has invalid defaultImplementCount ${exercise.defaultImplementCount}."
      }
      val activeVersion = versionById[exercise.activeVersionId]
        ?: return "Exercise '${exercise.uuid}' references missing activeVersionId '${exercise.activeVersionId}'."
      if (activeVersion.exerciseId != exercise.uuid) {
        return "Exercise '${exercise.uuid}' activeVersionId '${exercise.activeVersionId}' belongs to '${activeVersion.exerciseId}'."
      }
    }
    val dismissalIds = HashSet<String>(snapshot.softConsolidationDismissals.size)
    for (dismissal in snapshot.softConsolidationDismissals) {
      if (dismissal.id.isBlank() || !dismissalIds.add(dismissal.id)) {
        return "Duplicate or blank SoftConsolidationDismissal.id '${dismissal.id}'."
      }
      if (dismissal.exerciseId !in exerciseIds) {
        return "SoftConsolidationDismissal '${dismissal.id}' references missing Exercise '${dismissal.exerciseId}'."
      }
    }
    return null
  }

  private fun validatePlanning(
    snapshot: FullDataSnapshot,
    exerciseIds: Set<String>,
    templateIds: Set<String>,
    familyIds: Set<String>,
  ): String? {
    val branchIds = collectUniqueIds(snapshot.branches.map { it.id })
      ?: return "Duplicate or blank Branch.id."

    val linkKeys = HashSet<Pair<String, String>>(snapshot.branchTemplateLinks.size)
    for (link in snapshot.branchTemplateLinks) {
      if (!linkKeys.add(link.branchId to link.templateId)) {
        return "Duplicate BranchTemplateLink (${link.branchId}, ${link.templateId})."
      }
      if (link.branchId !in branchIds || link.templateId !in templateIds) {
        return "BranchTemplateLink (${link.branchId}, ${link.templateId}) references missing Branch or WorkoutTemplate."
      }
    }

    val itemIds = HashSet<String>(snapshot.templateItems.size)
    for (item in snapshot.templateItems) {
      if (item.id.isBlank() || !itemIds.add(item.id)) {
        return "Duplicate or blank TemplateItem.id '${item.id}'."
      }
      if (item.templateId !in templateIds) {
        return "TemplateItem '${item.id}' references missing WorkoutTemplate '${item.templateId}'."
      }
      if (item.itemType == TemplateItemType.EXACT_EXERCISE && item.exerciseId == null) {
        return "TemplateItem '${item.id}' of type EXACT_EXERCISE is missing exerciseId."
      }
      if (item.itemType == TemplateItemType.FAMILY_SLOT) {
        val famId = item.slotFamilyId
        if (famId.isNullOrBlank()) {
          return "TemplateItem '${item.id}' of type FAMILY_SLOT is missing slotFamilyId."
        }
        if (famId !in familyIds) {
          return "TemplateItem '${item.id}' references missing ExerciseFamily '$famId'."
        }
      }
      val slotFamId = item.slotFamilyId
      if (slotFamId != null && slotFamId !in familyIds) {
        return "TemplateItem '${item.id}' references missing ExerciseFamily '$slotFamId'."
      }
      val exId = item.exerciseId
      if (exId != null && exId !in exerciseIds) {
        return "TemplateItem '${item.id}' references missing Exercise '$exId'."
      }
    }

    val cycleIds = collectUniqueIds(snapshot.branchCycles.map { it.id })
      ?: return "Duplicate or blank BranchCycle.id."
    for (cycle in snapshot.branchCycles) {
      if (cycle.branchId !in branchIds) {
        return "BranchCycle '${cycle.id}' references missing Branch '${cycle.branchId}'."
      }
    }

    val cycleStateKeys = HashSet<Pair<String, String>>(snapshot.cycleTemplateStates.size)
    for (state in snapshot.cycleTemplateStates) {
      if (!cycleStateKeys.add(state.cycleId to state.templateId)) {
        return "Duplicate CycleTemplateState (${state.cycleId}, ${state.templateId})."
      }
      if (state.cycleId !in cycleIds || state.templateId !in templateIds) {
        return "CycleTemplateState (${state.cycleId}, ${state.templateId}) references missing BranchCycle or WorkoutTemplate."
      }
    }
    return null
  }

  private fun validateDraft(
    snapshot: FullDataSnapshot,
    exerciseIds: Set<String>,
    versionById: Map<String, ExerciseVersion>,
  ): String? {
    if (snapshot.drafts.size > 1) {
      return "Snapshot contains ${snapshot.drafts.size} drafts; at most 1 active Draft is allowed."
    }
    val draftIds = collectUniqueIds(snapshot.drafts.map { it.id })
      ?: return "Duplicate or blank Draft.id."
    val sectionIds = HashSet<String>(snapshot.draftSections.size)
    for (section in snapshot.draftSections) {
      if (section.id.isBlank() || !sectionIds.add(section.id)) {
        return "Duplicate or blank DraftSection.id '${section.id}'."
      }
      if (section.draftId !in draftIds) {
        return "DraftSection '${section.id}' references missing Draft '${section.draftId}'."
      }
    }

    val draftExercisesById = HashMap<String, DraftExercise>(snapshot.draftExercises.size)
    for (ex in snapshot.draftExercises) {
      if (ex.id.isBlank() || draftExercisesById.put(ex.id, ex) != null) {
        return "Duplicate or blank DraftExercise.id '${ex.id}'."
      }
      if (ex.sectionId !in sectionIds) {
        return "DraftExercise '${ex.id}' references missing DraftSection '${ex.sectionId}'."
      }
      if (ex.exerciseId !in exerciseIds) {
        return "DraftExercise '${ex.id}' references missing Exercise '${ex.exerciseId}'."
      }
      val version = versionById[ex.exerciseVersionId]
        ?: return "DraftExercise '${ex.id}' references missing ExerciseVersion '${ex.exerciseVersionId}'."
      if (version.exerciseId != ex.exerciseId) {
        return "DraftExercise '${ex.id}' version '${ex.exerciseVersionId}' does not belong to '${ex.exerciseId}'."
      }
    }

    val draftSetIds = HashSet<String>(snapshot.draftSets.size)
    for (set in snapshot.draftSets) {
      if (set.id.isBlank() || !draftSetIds.add(set.id)) {
        return "Duplicate or blank DraftSet.id '${set.id}'."
      }
      val parent = draftExercisesById[set.draftExerciseId]
        ?: return "DraftSet '${set.id}' references missing DraftExercise '${set.draftExerciseId}'."
      val version = versionById[set.exerciseVersionId]
        ?: return "DraftSet '${set.id}' references missing ExerciseVersion '${set.exerciseVersionId}'."
      if (version.exerciseId != parent.exerciseId) {
        return "DraftSet '${set.id}' version '${set.exerciseVersionId}' mismatches exercise '${parent.exerciseId}'."
      }
    }
    return null
  }
}
