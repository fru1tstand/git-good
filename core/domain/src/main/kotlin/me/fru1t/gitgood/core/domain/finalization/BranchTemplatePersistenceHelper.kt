package me.fru1t.gitgood.core.domain.finalization

import java.util.UUID
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.branches.BranchDraft
import me.fru1t.gitgood.core.contracts.branches.BranchProposal
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.WorkoutTemplate

/** Validation and atomic template/proposal persistence helpers for [ManageBranchCycleUseCaseImpl]. */
internal object BranchTemplatePersistenceHelper {

  fun validateTemplateDraft(draft: TemplateDraft): AppError.ValidationError? {
    if (draft.name.isBlank()) {
      return AppError.ValidationError("name", "Template name cannot be blank.")
    }
    if (draft.items.isEmpty()) {
      return AppError.ValidationError("items", "Template must contain at least 1 item.")
    }
    for (item in draft.items) {
      if (item.targetSetCount < 1) {
        return AppError.ValidationError("targetSetCount", "targetSetCount must be >= 1.")
      }
      if (item.reactiveGoalMin < 1 || item.reactiveGoalMin > item.reactiveGoalMax) {
        return AppError.ValidationError(
          "reactiveGoalMin",
          "reactiveGoalMin (${item.reactiveGoalMin}) must be in 1..reactiveGoalMax (${item.reactiveGoalMax}).",
        )
      }
      if (item.itemType == TemplateItemType.EXACT_EXERCISE && item.exerciseId.isNullOrBlank()) {
        return AppError.ValidationError("exerciseId", "EXACT_EXERCISE item requires exerciseId.")
      }
      if (item.itemType == TemplateItemType.MUSCLE_SLOT && item.slotMajorMuscleId == null) {
        return AppError.ValidationError("slotMajorMuscleId", "MUSCLE_SLOT item requires slotMajorMuscleId.")
      }
      if (item.itemType == TemplateItemType.FAMILY_SLOT && item.slotFamilyId.isNullOrBlank()) {
        return AppError.ValidationError("slotFamilyId", "FAMILY_SLOT item requires slotFamilyId.")
      }
    }
    return null
  }

  fun validateBranchDraft(draft: BranchDraft): AppError.ValidationError? {
    if (draft.name.isBlank()) {
      return AppError.ValidationError("name", "Branch name cannot be blank.")
    }
    if (draft.orderedTemplateIds.size !in 2..7) {
      return AppError.ValidationError(
        "orderedTemplateIds",
        "Branch must contain between 2 and 7 templates (got ${draft.orderedTemplateIds.size}).",
      )
    }
    if (draft.orderedTemplateIds.distinct().size != draft.orderedTemplateIds.size) {
      return AppError.ValidationError("orderedTemplateIds", "Duplicate template IDs are not allowed in a Branch.")
    }
    return null
  }

  fun buildTemplateItems(
    templateId: String,
    draft: TemplateDraft,
    nowUtc: Long,
  ): List<TemplateItem> = draft.items.mapIndexed { idx, item ->
    TemplateItem(
      id = item.id ?: "${templateId}_item_${idx}_$nowUtc",
      templateId = templateId,
      sortOrder = idx,
      itemType = item.itemType,
      exerciseId = item.exerciseId,
      slotFamilyId = item.slotFamilyId,
      slotMajorMuscleId = item.slotMajorMuscleId,
      slotSubRegionId = item.slotSubRegionId,
      slotMovementVerb = item.slotMovementVerb,
      customSectionTitle = item.customSectionTitle,
      targetSetCount = item.targetSetCount,
      reactiveGoalMin = item.reactiveGoalMin,
      reactiveGoalMax = item.reactiveGoalMax,
      warmupSetCount = item.warmupSetCount,
      warmupFlags = item.warmupFlags,
      restSecondsOverride = item.restSecondsOverride,
      supersetGroupId = null,
      targetZone = item.targetZone,
      stationPresetOverrideId = item.stationPresetOverrideId,
      setupNotesOverride = item.setupNotesOverride,
      needsStationDefaultPrompt = item.needsStationDefaultPrompt,
    )
  }

  suspend fun persistProposalExercisesAndTemplates(
    proposal: BranchProposal,
    exerciseStore: ExerciseStore,
    branchTemplateStore: BranchTemplateStore,
    nowUtc: Long,
  ): List<String> {
    val existingByName = exerciseStore.getAllExercises()
      .associateBy { it.exercise.canonicalName.lowercase() }
    val families = exerciseStore.observeFamilies().first().toMutableList()
    val createdIdByName = LinkedHashMap<String, String>()

    for (proposed in proposal.proposedNewExercises) {
      val key = proposed.canonicalName.lowercase()
      val existing = existingByName[key]
      if (existing != null) {
        createdIdByName[key] = existing.exercise.uuid
        continue
      }
      val dim = proposed.measurementProfile.reactiveDimension
      val primary = proposed.majorSubregionRatios.primaryMuscleOrNull()
        ?: proposed.majorSubregionRatios.majorWeights.keys.firstOrNull()
        ?: MajorMuscleGroup.CHEST
      val family = families.firstOrNull { it.reactiveDimension == dim && it.primaryMuscle == primary }
        ?: families.firstOrNull { it.reactiveDimension == dim }
        ?: exerciseStore.createFamily(
          name = "${proposed.canonicalName} Family",
          primaryMuscle = primary,
          reactiveDimension = dim,
        ).also { families.add(it) }
      val exId = "ex_${nowUtc}_${UUID.randomUUID().toString().take(8)}"
      val verId = "${exId}_v1"
      val exercise = Exercise(
        uuid = exId,
        canonicalName = proposed.canonicalName,
        synonyms = proposed.synonyms,
        activeVersionId = verId,
        movementVerb = proposed.movementVerb,
        equipmentType = proposed.equipmentType,
        defaultLoadMode = proposed.defaultLoadMode,
        bodyweightFraction = proposed.bodyweightFraction,
        fixtures = proposed.fixtures,
        setupNotes = proposed.setupNotes,
        defaultRestSeconds = proposed.defaultRestSeconds,
        createdAtUtc = nowUtc,
      )
      val version = ExerciseVersion(
        id = verId,
        exerciseId = exId,
        versionNum = 1,
        majorSubregionRatios = proposed.majorSubregionRatios,
        measurementProfile = proposed.measurementProfile,
        familyId = family.id,
        systemicCostFactor = proposed.systemicCostFactor,
        createdAtUtc = nowUtc,
      )
      exerciseStore.upsertExerciseAndVersion(exercise, version)
      createdIdByName[key] = exId
    }

    return proposal.templates.map { tplDraft ->
      val tplId = "tpl_${nowUtc}_${UUID.randomUUID().toString().take(8)}"
      val items = buildTemplateItems(tplId, tplDraft, nowUtc)
      val tpl = WorkoutTemplate(
        id = tplId,
        name = tplDraft.name.trim(),
        createdAtUtc = nowUtc,
        updatedAtUtc = nowUtc,
      )
      branchTemplateStore.upsertTemplate(WorkoutTemplateWithItems(tpl, items))
      tplId
    }
  }
}
