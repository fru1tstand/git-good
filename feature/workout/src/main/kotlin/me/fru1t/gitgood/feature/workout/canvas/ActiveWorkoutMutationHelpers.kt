package me.fru1t.gitgood.feature.workout.canvas

import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.MetricPatch
import me.fru1t.gitgood.core.contracts.workout.UnilateralSplitPatch
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiEvent

/** Pure state calculation helpers supporting [ActiveWorkoutViewModel] mutations. */
internal object ActiveWorkoutMutationHelpers {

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
      )
    } else {
      MetricPatch(
        plannedAnchor = event.anchorValue,
        plannedReactive = event.reactiveValue,
        actualReactiveLeft = event.leftReactive,
        actualReactiveRight = event.rightReactive,
        pinnedValues = event.pinnedValues,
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

  fun formatAppError(error: AppError): String = when (error) {
    is AppError.ValidationError -> error.reason
    is AppError.InvariantBlocked -> error.reason
    is AppError.Conflict -> error.details
    is AppError.NotFound -> "${error.entity} not found"
    else -> "Action failed: $error"
  }
}
