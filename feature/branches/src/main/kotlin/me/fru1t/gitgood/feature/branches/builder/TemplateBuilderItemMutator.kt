package me.fru1t.gitgood.feature.branches.builder

import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.nav.SelectedMuscleSlotResult
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.TemplateItemType

/** Pure immutable list/item mutation helpers for [TemplateBuilderViewModel]. */
internal object TemplateBuilderItemMutator {

  fun decodeMuscleSlot(rawJson: String): SelectedMuscleSlotResult? = runCatching {
    Json.decodeFromString(SelectedMuscleSlotResult.serializer(), rawJson)
  }.getOrNull()

  fun newExerciseItem(
    localId: String,
    exerciseId: String,
    exerciseWithVersion: ExerciseWithActiveVersion? = null,
  ): EditableTemplateItem {
    val profile = exerciseWithVersion?.activeVersion?.measurementProfile
    val reactive = profile?.reactiveDimension ?: ReactiveDimension.REPS
    val isSteadyCardio = profile?.isSteadyStateCardio == true
    val (sets, minText, maxText) = defaultGoalsFor(reactive, isSteadyCardio)
    return EditableTemplateItem(
      localId = localId,
      itemType = TemplateItemType.EXACT_EXERCISE,
      exerciseId = exerciseId,
      targetSetCount = sets,
      reactiveGoalMinText = minText,
      reactiveGoalMaxText = maxText,
    )
  }

  fun newFamilySlotItem(
    localId: String,
    familyId: String,
    family: ExerciseFamily? = null,
  ): EditableTemplateItem {
    val reactive = family?.reactiveDimension ?: ReactiveDimension.REPS
    val isSteadyCardio = family?.primaryMuscle == MajorMuscleGroup.CARDIO && reactive == ReactiveDimension.DURATION
    val (sets, minText, maxText) = defaultGoalsFor(reactive, isSteadyCardio)
    return EditableTemplateItem(
      localId = localId,
      itemType = TemplateItemType.FAMILY_SLOT,
      slotFamilyId = familyId,
      targetSetCount = sets,
      reactiveGoalMinText = minText,
      reactiveGoalMaxText = maxText,
    )
  }

  fun newMuscleSlotItem(localId: String, slot: SelectedMuscleSlotResult): EditableTemplateItem {
    val isCardio = slot.majorMuscle == MajorMuscleGroup.CARDIO
    val (sets, minText, maxText) = if (isCardio) {
      Triple(1, "12:00", "12:00")
    } else {
      Triple(3, "8", "12")
    }
    return EditableTemplateItem(
      localId = localId,
      itemType = TemplateItemType.MUSCLE_SLOT,
      slotMajorMuscle = slot.majorMuscle,
      slotSubRegion = slot.subRegion,
      slotMovementVerb = slot.movementVerb,
      targetSetCount = sets,
      reactiveGoalMinText = minText,
      reactiveGoalMaxText = maxText,
    )
  }

  fun replaceSlotWithExercise(
    items: List<EditableTemplateItem>,
    slotLocalId: String,
    exerciseId: String,
    exerciseWithVersion: ExerciseWithActiveVersion? = null,
  ): List<EditableTemplateItem> {
    val idx = items.indexOfFirst { it.localId == slotLocalId }
    if (idx < 0) return items + newExerciseItem(slotLocalId, exerciseId, exerciseWithVersion)
    val existing = items[idx]
    val fresh = newExerciseItem(existing.localId, exerciseId, exerciseWithVersion)
    val prevReactive = if (existing.slotMajorMuscle == MajorMuscleGroup.CARDIO) {
      ReactiveDimension.DURATION
    } else {
      ReactiveDimension.REPS
    }
    val nextReactive = exerciseWithVersion?.activeVersion?.measurementProfile?.reactiveDimension
      ?: ReactiveDimension.REPS
    val originMuscle = existing.slotMajorMuscle ?: existing.originSlotMajorMuscle
    val replaced = if (prevReactive == nextReactive) {
      fresh.copy(
        persistedId = existing.persistedId,
        customSectionTitle = existing.customSectionTitle,
        targetSetCount = existing.targetSetCount,
        reactiveGoalMinText = existing.reactiveGoalMinText,
        reactiveGoalMaxText = existing.reactiveGoalMaxText,
        warmupSetCount = existing.warmupSetCount,
        warmupFlags = existing.warmupFlags,
        restSecondsOverride = existing.restSecondsOverride,
        targetZone = existing.targetZone,
        originSlotMajorMuscle = originMuscle,
      )
    } else {
      fresh.copy(
        persistedId = existing.persistedId,
        customSectionTitle = existing.customSectionTitle,
        targetSetCount = existing.targetSetCount.coerceAtLeast(1),
        warmupSetCount = existing.warmupSetCount,
        warmupFlags = existing.warmupFlags,
        restSecondsOverride = existing.restSecondsOverride,
        originSlotMajorMuscle = originMuscle,
      )
    }
    return items.toMutableList().apply { set(idx, replaced) }
  }

  fun clearExerciseToSlot(
    items: List<EditableTemplateItem>,
    localId: String,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
  ): List<EditableTemplateItem> {
    val idx = items.indexOfFirst { it.localId == localId }
    if (idx < 0) return items
    val existing = items[idx]
    if (existing.itemType != TemplateItemType.EXACT_EXERCISE) return items
    val exWithVersion = existing.exerciseId?.let { exercisesById[it] }
    val muscle = existing.originSlotMajorMuscle
      ?: exWithVersion?.activeVersion?.majorSubregionRatios?.primaryMuscleOrNull()
      ?: exWithVersion?.family?.primaryMuscle
      ?: MajorMuscleGroup.CHEST
    val reverted = newMuscleSlotItem(existing.localId, SelectedMuscleSlotResult(muscle))
      .copy(persistedId = existing.persistedId)
    return items.toMutableList().apply { set(idx, reverted) }
  }

  private fun defaultGoalsFor(reactive: ReactiveDimension, isSteadyCardio: Boolean): Triple<Int, String, String> =
    when (reactive) {
      ReactiveDimension.REPS -> Triple(3, "8", "12")
      ReactiveDimension.DURATION -> if (isSteadyCardio) Triple(1, "12:00", "12:00") else Triple(3, "00:45", "01:00")
      ReactiveDimension.DISTANCE -> Triple(3, "40", "40")
      ReactiveDimension.CYCLES -> Triple(3, "3", "3")
    }

  fun updateSlotMuscle(item: EditableTemplateItem, muscle: MajorMuscleGroup): EditableTemplateItem {
    val nextSub = item.slotSubRegion?.takeIf { it.parentGroup == muscle }
    val wasCardio = item.slotMajorMuscle == MajorMuscleGroup.CARDIO
    val isCardio = muscle == MajorMuscleGroup.CARDIO
    if (wasCardio == isCardio) return item.copy(slotMajorMuscle = muscle, slotSubRegion = nextSub)
    val (sets, minText, maxText) = if (isCardio) Triple(1, "12:00", "12:00") else Triple(3, "8", "12")
    return item.copy(
      slotMajorMuscle = muscle,
      slotSubRegion = nextSub,
      targetSetCount = sets,
      reactiveGoalMinText = minText,
      reactiveGoalMaxText = maxText,
      warmupSetCount = 0,
      warmupFlags = emptyList(),
      targetZone = if (isCardio) item.targetZone else null,
    )
  }

  fun adjustSetCount(
    item: EditableTemplateItem,
    delta: Int,
  ): EditableTemplateItem = TemplateBuilderSetMutator.adjustSetCount(item, delta)

  fun adjustWarmupCount(
    item: EditableTemplateItem,
    delta: Int,
  ): EditableTemplateItem = TemplateBuilderSetMutator.adjustWarmupCount(item, delta)

  fun removeSetRow(
    items: List<EditableTemplateItem>,
    localId: String,
    rowIndex: Int,
  ): List<EditableTemplateItem> = TemplateBuilderSetMutator.removeSetRow(items, localId, rowIndex)

  fun moveItem(
    items: List<EditableTemplateItem>,
    localId: String,
    offset: Int,
  ): List<EditableTemplateItem> {
    val idx = items.indexOfFirst { it.localId == localId }
    if (idx < 0) return items
    val targetIdx = idx + offset
    if (targetIdx !in items.indices) return items
    val mutable = items.toMutableList()
    val item = mutable.removeAt(idx)
    mutable.add(targetIdx, item)
    return mutable
  }

  fun reorderItems(
    items: List<EditableTemplateItem>,
    orderedLocalIds: List<String>,
  ): List<EditableTemplateItem> {
    val byId = items.associateBy { it.localId }
    val seen = orderedLocalIds.toSet()
    val reordered = orderedLocalIds.mapNotNull { byId[it] }
    val remaining = items.filterNot { it.localId in seen }
    return reordered + remaining
  }

  fun removeItem(
    items: List<EditableTemplateItem>,
    localId: String,
  ): List<EditableTemplateItem> = items.filterNot { it.localId == localId }
}
