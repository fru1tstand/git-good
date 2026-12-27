package me.fru1t.gitgood.feature.workout.canvas

import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftMuscleSlotItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.CanvasOrderEntry
import me.fru1t.gitgood.core.contracts.workout.MetricPatch
import me.fru1t.gitgood.core.contracts.workout.UnilateralSplitPatch
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiEvent

/** Pure state calculation helpers supporting [ActiveWorkoutViewModel] mutations. */
internal object ActiveWorkoutMutationHelpers {

  fun buildOrderedCanvasItems(
    sections: List<ActiveDraftSectionItem>,
    muscleSlots: List<ActiveDraftMuscleSlotItem>,
  ): List<CanvasListItem> = buildList {
    sections.filter { it.plannedSets.isNotEmpty() }.forEach { add(CanvasListItem.SectionItem(it)) }
    muscleSlots.forEach { add(CanvasListItem.SlotItem(it)) }
  }.sortedWith(
    compareBy<CanvasListItem>(
      { it.sortOrder },
      { if (it is CanvasListItem.SectionItem) 0 else 1 },
    ),
  )

  fun reorderCanvasEntriesByMove(
    sections: List<ActiveDraftSectionItem>,
    muscleSlots: List<ActiveDraftMuscleSlotItem>,
    targetEntry: CanvasOrderEntry,
    delta: Int,
  ): List<CanvasOrderEntry>? {
    val visibleEntries = buildOrderedCanvasItems(sections, muscleSlots).map { it.entry }
    val index = visibleEntries.indexOf(targetEntry)
    val targetIndex = index + delta
    if (index < 0 || targetIndex !in visibleEntries.indices) return null
    val reorderedVisible = visibleEntries.toMutableList().apply {
      add(targetIndex, removeAt(index))
    }
    val hiddenCompletedOnly = sections
      .filter { it.plannedSets.isEmpty() }
      .map { CanvasOrderEntry.Section(it.sectionId) }
    return hiddenCompletedOnly + reorderedVisible
  }

  fun reorderSectionIds(
    sections: List<ActiveDraftSectionItem>,
    sectionId: String,
    delta: Int,
  ): List<String>? {
    val index = sections.indexOfFirst { it.sectionId == sectionId }
    val targetIndex = index + delta
    if (index < 0 || targetIndex !in sections.indices) return null
    return sections.map { it.sectionId }.toMutableList().apply {
      val moved = removeAt(index)
      add(targetIndex, moved)
    }
  }

  fun reorderRowIdsInSection(
    section: ActiveDraftSectionItem,
    setId: String,
    delta: Int,
  ): List<String>? {
    val isCompleted = section.completedSets.any { it.setId == setId }
    val block = if (isCompleted) section.completedSets else section.plannedSets
    val otherBlock = if (isCompleted) section.plannedSets else section.completedSets
    val idx = block.indexOfFirst { it.setId == setId }
    val targetIdx = idx + delta
    if (idx < 0 || targetIdx !in block.indices) return null
    val reorderedBlock = block.map { it.setId }.toMutableList().apply {
      val item = removeAt(idx)
      add(targetIdx, item)
    }
    return if (isCompleted) {
      reorderedBlock + otherBlock.map { it.setId }
    } else {
      otherBlock.map { it.setId } + reorderedBlock
    }
  }

  fun buildMetricPatch(
    draft: ActiveDraftState?,
    event: SetEntryUiEvent.SaveMetrics,
  ): MetricPatch {
    val isCompleted = draft
      ?.let { ActiveWorkoutUiMapper.findSetAndExercise(it, event.setId)?.first?.isCompleted } == true
    return if (isCompleted) {
      MetricPatch(
        actualAnchor = event.anchorValue,
        actualReactive = event.reactiveValue,
        actualReactiveLeft = event.leftReactive,
        actualReactiveRight = event.rightReactive,
        pinnedValues = event.pinnedValues,
        targetZone = event.targetZone,
        clearTargetZone = event.clearTargetZone,
      )
    } else {
      MetricPatch(
        plannedAnchor = event.anchorValue,
        plannedReactive = event.reactiveValue,
        actualReactiveLeft = event.leftReactive,
        actualReactiveRight = event.rightReactive,
        pinnedValues = event.pinnedValues,
        targetZone = event.targetZone,
        clearTargetZone = event.clearTargetZone,
      )
    }
  }

  fun buildUnilateralTogglePatch(
    draft: ActiveDraftState?,
    setId: String,
  ): UnilateralSplitPatch? {
    val (set, _) = draft?.let { ActiveWorkoutUiMapper.findSetAndExercise(it, setId) } ?: return null
    val nextEnabled = !set.isUnilateralSplit
    val seedReactive = set.actualReactive ?: set.plannedReactive
    return UnilateralSplitPatch(
      enabled = nextEnabled,
      leftReactive = if (nextEnabled) (set.actualReactiveLeft ?: seedReactive) else null,
      rightReactive = if (nextEnabled) (set.actualReactiveRight ?: seedReactive) else null,
    )
  }

  fun buildUnifiedCompletedSets(draft: ActiveDraftState): List<CompletedCanvasSetRow> {
    data class RawRow(
      val sectionId: String,
      val isSupersetSection: Boolean,
      val set: ActiveDraftSetItem,
      val exercise: ActiveDraftExerciseItem,
    )
    val raw = draft.sections.flatMap { section ->
      section.completedSets.map { set ->
        val ex = section.exercises.firstOrNull { it.draftExerciseId == set.draftExerciseId }
          ?: section.exercises.first()
        RawRow(section.sectionId, section.isSupersetGroup, set, ex)
      }
    }.sortedWith(compareBy<RawRow>({ it.set.completedAtUtc ?: Long.MAX_VALUE }, { it.set.sequenceIndex }))
    if (raw.isEmpty()) return emptyList()

    val incompleteExerciseIds = draft.sections
      .flatMap { it.plannedSets }
      .mapTo(HashSet()) { it.draftExerciseId }
    val working = raw.filter { !it.set.attributes.warmup }
    val autoSupersetIds = HashSet<String>()
    working.forEachIndexed { i, row ->
      val prev = working.getOrNull(i - 1)
      val next = working.getOrNull(i + 1)
      val exId = row.set.draftExerciseId
      val earlierSameAfterDiff = prev != null && prev.set.draftExerciseId != exId &&
        working.subList(0, i - 1).any { it.set.draftExerciseId == exId }
      val laterSameAfterDiff = next != null && next.set.draftExerciseId != exId &&
        (i + 2 <= working.lastIndex) && working.subList(i + 2, working.size).any { it.set.draftExerciseId == exId }
      val sandwiched = prev != null && next != null &&
        prev.set.draftExerciseId != exId && next.set.draftExerciseId != exId &&
        prev.set.draftExerciseId == next.set.draftExerciseId
      val mixedWhilePrevOpen = prev != null && prev.set.draftExerciseId != exId &&
        prev.set.draftExerciseId in incompleteExerciseIds
      val switchedAwayEarly = next != null && next.set.draftExerciseId != exId &&
        exId in incompleteExerciseIds
      if (row.isSupersetSection || earlierSameAfterDiff || laterSameAfterDiff || sandwiched ||
        mixedWhilePrevOpen || switchedAwayEarly
      ) {
        autoSupersetIds.add(row.set.setId)
      }
    }

    val slotByExercise = LinkedHashMap<String, Int>()
    return raw.map { row ->
      val slotIndex = slotByExercise.getOrPut(row.set.draftExerciseId) { slotByExercise.size }
      CompletedCanvasSetRow(
        sectionId = row.sectionId,
        set = row.set,
        exercise = row.exercise,
        isAutoSuperset = row.isSupersetSection || row.set.setId in autoSupersetIds,
        supersetSlotIndex = slotIndex,
      )
    }
  }

  fun formatAppError(error: AppError): String = when (error) {
    is AppError.ValidationError -> error.reason
    is AppError.InvariantBlocked -> error.reason
    is AppError.Conflict -> error.details
    is AppError.NotFound -> "${error.entity} not found"
    else -> "Action failed: $error"
  }
}
