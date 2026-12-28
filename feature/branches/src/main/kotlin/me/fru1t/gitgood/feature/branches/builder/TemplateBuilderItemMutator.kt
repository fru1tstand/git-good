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
        supersetGroupId = existing.supersetGroupId,
        targetZone = existing.targetZone,
      )
    } else {
      fresh.copy(
        persistedId = existing.persistedId,
        customSectionTitle = existing.customSectionTitle,
        targetSetCount = existing.targetSetCount.coerceAtLeast(1),
        warmupSetCount = existing.warmupSetCount,
        warmupFlags = existing.warmupFlags,
        restSecondsOverride = existing.restSecondsOverride,
        supersetGroupId = existing.supersetGroupId,
      )
    }
    return items.toMutableList().apply { set(idx, replaced) }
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
  ): EditableTemplateItem {
    val nextCount = (item.targetSetCount + delta).coerceAtLeast(1)
    val totalRows = nextCount + item.warmupSetCount
    val nextFlags = List(totalRows) { idx ->
      item.warmupFlags.getOrElse(idx) { idx < item.warmupSetCount }
    }
    return item.copy(targetSetCount = nextCount, warmupFlags = nextFlags)
  }

  fun adjustWarmupCount(
    item: EditableTemplateItem,
    delta: Int,
  ): EditableTemplateItem {
    val nextWarmups = (item.warmupSetCount + delta).coerceAtLeast(0)
    val totalRows = item.targetSetCount + nextWarmups
    val nextFlags = List(totalRows) { idx -> idx < nextWarmups }
    return item.copy(warmupSetCount = nextWarmups, warmupFlags = nextFlags)
  }

  fun toggleWarmupFlag(
    item: EditableTemplateItem,
    rowIndex: Int,
  ): EditableTemplateItem {
    val totalRows = item.targetSetCount + item.warmupSetCount
    val flags = MutableList(totalRows) { idx ->
      item.warmupFlags.getOrElse(idx) { idx < item.warmupSetCount }
    }
    if (rowIndex in flags.indices) {
      flags[rowIndex] = !flags[rowIndex]
    }
    return item.copy(warmupSetCount = flags.count { it }, warmupFlags = flags)
  }

  fun removeSetRow(
    items: List<EditableTemplateItem>,
    localId: String,
    rowIndex: Int,
  ): List<EditableTemplateItem> {
    val item = items.firstOrNull { it.localId == localId } ?: return items
    val flags = List(item.targetSetCount + item.warmupSetCount) { idx ->
      item.warmupFlags.getOrElse(idx) { idx < item.warmupSetCount }
    }
    if (rowIndex !in flags.indices) return items
    if (flags[rowIndex]) {
      val nextFlags = flags.toMutableList().apply { removeAt(rowIndex) }
      val updated = item.copy(
        warmupSetCount = (item.warmupSetCount - 1).coerceAtLeast(0),
        warmupFlags = nextFlags,
      )
      return items.map { if (it.localId == localId) updated else it }
    }
    val nextTargetSetCount = item.targetSetCount - 1
    if (nextTargetSetCount < 1) {
      return removeItem(items, localId)
    }
    val nextFlags = flags.toMutableList().apply { removeAt(rowIndex) }
    val updated = item.copy(
      targetSetCount = nextTargetSetCount,
      warmupFlags = nextFlags,
    )
    return items.map { if (it.localId == localId) updated else it }
  }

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
  ): List<EditableTemplateItem> {
    val removedGroup = items.firstOrNull { it.localId == localId }?.supersetGroupId
    return normalizeSupersetGroups(
      items = items.filterNot { it.localId == localId },
      affectedGroupId = removedGroup,
    )
  }

  fun toggleSupersetWithNext(
    items: List<EditableTemplateItem>,
    localId: String,
    allocateGroupId: () -> String,
  ): List<EditableTemplateItem> {
    val idx = items.indexOfFirst { it.localId == localId }
    if (idx < 0 || idx >= items.lastIndex) return items
    val current = items[idx]
    val next = items[idx + 1]
    val mutable = items.toMutableList()
    return if (current.supersetGroupId != null && current.supersetGroupId == next.supersetGroupId) {
      val groupId = current.supersetGroupId
      mutable[idx] = current.copy(supersetGroupId = null)
      normalizeSupersetGroups(mutable, groupId)
    } else {
      val groupId = current.supersetGroupId ?: next.supersetGroupId ?: allocateGroupId()
      mutable[idx] = current.copy(supersetGroupId = groupId)
      mutable[idx + 1] = next.copy(supersetGroupId = groupId)
      mutable
    }
  }

  fun ungroupSuperset(
    items: List<EditableTemplateItem>,
    localId: String,
  ): List<EditableTemplateItem> {
    val groupId = items.firstOrNull { it.localId == localId }?.supersetGroupId ?: return items
    val updated = items.map {
      if (it.localId == localId) it.copy(supersetGroupId = null) else it
    }
    return normalizeSupersetGroups(updated, groupId)
  }

  private fun normalizeSupersetGroups(
    items: List<EditableTemplateItem>,
    affectedGroupId: String?,
  ): List<EditableTemplateItem> {
    if (affectedGroupId == null) return items
    if (items.count { it.supersetGroupId == affectedGroupId } >= 2) return items
    return items.map {
      if (it.supersetGroupId == affectedGroupId) it.copy(supersetGroupId = null) else it
    }
  }
}
