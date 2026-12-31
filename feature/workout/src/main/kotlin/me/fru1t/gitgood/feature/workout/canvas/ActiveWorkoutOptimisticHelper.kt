package me.fru1t.gitgood.feature.workout.canvas

import me.fru1t.gitgood.core.contracts.common.UndoToken
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.feature.workout.entry.MetricEffortPreviewUi
import me.fru1t.gitgood.feature.workout.entry.MetricTargetField

/** Internal overlay target tracked by [ActiveWorkoutViewModel]. */
sealed interface OverlayTarget {
  data class MetricEditor(
    val setId: String,
    val isCustomAchievedCompletion: Boolean,
    val initialField: MetricTargetField,
    val effortPreview: MetricEffortPreviewUi? = null,
  ) : OverlayTarget

  data class AttributesPopover(val setId: String) : OverlayTarget
}

/** Internal ephemeral UI flags combined with domain streams. */
data class CanvasInteractionFlags(
  val isDrawerOpen: Boolean = false,
  val isPauseDialogVisible: Boolean = false,
  val isDiscardConfirmVisible: Boolean = false,
  val isCommitting: Boolean = false,
  val pendingUndoToken: UndoToken? = null,
  val statusMessage: String? = null,
  val overlayTarget: OverlayTarget? = null,
  val optimisticCompletedOrder: Map<String, Long> = emptyMap(),
  val optimisticUncompletedIds: Set<String> = emptySet(),
  val pendingTargetPropagation: PendingTargetPropagation? = null,
  val effortCascadeToken: Int = 0,
  val propagationPopEvent: PropagationPopEvent? = null,
)

/** Pure helpers for optimistic set completion transitions. */
internal object ActiveWorkoutOptimisticHelper {

  fun applyOptimisticCompletions(
    draft: ActiveDraftState,
    flags: CanvasInteractionFlags,
  ): ActiveDraftState {
    if (flags.optimisticCompletedOrder.isEmpty() && flags.optimisticUncompletedIds.isEmpty()) {
      return draft
    }
    val maxCompletedAt = draft.sections
      .asSequence()
      .flatMap { it.completedSets.asSequence() }
      .mapNotNull { it.completedAtUtc }
      .maxOrNull() ?: 0L

    val updatedSections = draft.sections.map { section ->
      val updatedExercises = section.exercises.map { ex ->
        ex.copy(
          sets = ex.sets.map { set ->
            projectSet(set, flags, maxCompletedAt)
          },
        )
      }
      val allSetsById = updatedExercises.flatMap { it.sets }.associateBy { it.setId }
      val orderedCompleted = allSetsById.values
        .filter { it.isCompleted }
        .sortedWith(compareBy<ActiveDraftSetItem>({ it.completedAtUtc ?: Long.MAX_VALUE }, { it.sequenceIndex }))
      val orderedPlanned = allSetsById.values
        .filter { !it.isCompleted }
        .sortedWith(compareBy<ActiveDraftSetItem> { it.sequenceIndex }.thenBy { it.setId })

      section.copy(
        exercises = updatedExercises,
        completedSets = orderedCompleted,
        plannedSets = orderedPlanned,
      )
    }

    val allSets = updatedSections.flatMap { it.exercises }.flatMap { it.sets }
    val completedCount = allSets.count { it.isCompleted }
    val totalCount = allSets.size
    val completedReps = allSets
      .asSequence()
      .filter { it.isCompleted }
      .sumOf(::completedSetReps)
    val completedExercises = updatedSections
      .flatMap { it.exercises }
      .count { ex -> ex.sets.isNotEmpty() && ex.sets.all { it.isCompleted } }

    return draft.copy(
      sections = updatedSections,
      completedSetRowsCount = completedCount,
      totalSetRowsCount = totalCount,
      totalCompletedReps = completedReps,
      totalCompletedExercises = completedExercises,
      showDoneButton = totalCount >= 1 && completedCount == totalCount,
      state = if (completedCount > 0 && draft.state == DraftState.DRAFT) DraftState.ACTIVE else draft.state,
      isEffortLocked = if (completedCount > 0) true else draft.isEffortLocked,
    )
  }

  fun pruneConfirmedOptimisticFlags(
    draft: ActiveDraftState?,
    flags: CanvasInteractionFlags,
  ): CanvasInteractionFlags {
    if (flags.optimisticCompletedOrder.isEmpty() && flags.optimisticUncompletedIds.isEmpty()) {
      return flags
    }
    if (draft == null) {
      return flags.copy(optimisticCompletedOrder = emptyMap(), optimisticUncompletedIds = emptySet())
    }
    val setsById = draft.sections
      .asSequence()
      .flatMap { it.exercises.asSequence() }
      .flatMap { it.sets.asSequence() }
      .associateBy { it.setId }

    val nextCompleted = flags.optimisticCompletedOrder.filterKeys { id -> setsById[id]?.isCompleted == false }
    val nextUncompleted = flags.optimisticUncompletedIds.filterTo(HashSet()) { id -> setsById[id]?.isCompleted == true }
    if (nextCompleted == flags.optimisticCompletedOrder && nextUncompleted == flags.optimisticUncompletedIds) {
      return flags
    }
    return flags.copy(optimisticCompletedOrder = nextCompleted, optimisticUncompletedIds = nextUncompleted)
  }

  fun markOptimisticComplete(
    flags: CanvasInteractionFlags,
    setId: String,
    orderSeq: Long,
  ): CanvasInteractionFlags = flags.copy(
    optimisticCompletedOrder = flags.optimisticCompletedOrder + (setId to orderSeq),
    optimisticUncompletedIds = flags.optimisticUncompletedIds - setId,
    pendingTargetPropagation = null,
  )

  fun rollbackOptimisticComplete(flags: CanvasInteractionFlags, setId: String): CanvasInteractionFlags =
    flags.copy(optimisticCompletedOrder = flags.optimisticCompletedOrder - setId)

  fun markOptimisticUncomplete(flags: CanvasInteractionFlags, setId: String): CanvasInteractionFlags =
    flags.copy(
      optimisticUncompletedIds = flags.optimisticUncompletedIds + setId,
      optimisticCompletedOrder = flags.optimisticCompletedOrder - setId,
    )

  fun rollbackOptimisticUncomplete(flags: CanvasInteractionFlags, setId: String): CanvasInteractionFlags =
    flags.copy(optimisticUncompletedIds = flags.optimisticUncompletedIds - setId)

  private fun projectSet(
    set: ActiveDraftSetItem,
    flags: CanvasInteractionFlags,
    maxCompletedAt: Long,
  ): ActiveDraftSetItem {
    val completeSeq = flags.optimisticCompletedOrder[set.setId]
    if (completeSeq != null && !set.isCompleted) {
      val provisionalCompletedAt = if (maxCompletedAt > 0L) maxCompletedAt + completeSeq else null
      val fallbackR = set.actualReactive ?: set.plannedReactive ?: 0
      val optLeft = if (set.isUnilateralSplit) {
        set.actualReactiveLeft ?: set.plannedReactiveLeft ?: fallbackR
      } else {
        set.actualReactiveLeft
      }
      val optRight = if (set.isUnilateralSplit) {
        set.actualReactiveRight ?: set.plannedReactiveRight ?: fallbackR
      } else {
        set.actualReactiveRight
      }
      val optReactive = if (set.isUnilateralSplit && optLeft != null && optRight != null) {
        set.actualReactive ?: ((optLeft + optRight) / 2)
      } else {
        fallbackR
      }
      return set.copy(
        isCompleted = true,
        completedAtUtc = provisionalCompletedAt,
        actualAnchor = set.actualAnchor ?: set.plannedAnchor ?: 0.0,
        actualReactive = optReactive,
        actualReactiveLeft = optLeft,
        actualReactiveRight = optRight,
      )
    }
    if (set.setId in flags.optimisticUncompletedIds && set.isCompleted) {
      return set.copy(isCompleted = false, completedAtUtc = null)
    }
    return set
  }

  private fun completedSetReps(set: ActiveDraftSetItem): Int {
    val left = set.actualReactiveLeft
    val right = set.actualReactiveRight
    return if (set.isUnilateralSplit && left != null && right != null) {
      (left + right) / 2
    } else {
      set.actualReactive ?: set.plannedReactive ?: 0
    }
  }
}
