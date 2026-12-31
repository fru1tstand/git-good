package me.fru1t.gitgood.feature.workout.canvas

import me.fru1t.gitgood.core.contracts.common.UndoToken
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.feature.workout.entry.MetricEffortPreviewUi
import me.fru1t.gitgood.feature.workout.entry.MetricTargetField
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiEvent
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiMapper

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

/** Pending inline target-propagation prompt anchored to an edited planned set card. */
data class PendingTargetPropagation(
  val sourceSetId: String,
  val anchorValue: Double?,
  val reactiveValue: Int?,
  val leftReactive: Int?,
  val rightReactive: Int?,
  val pinAnchor: Boolean,
  val pinReactive: Boolean,
)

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
)

/** Pure helpers for optimistic set completion transitions and target-propagation prompts. */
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

  fun buildPendingPropagation(
    draft: ActiveDraftState?,
    event: SetEntryUiEvent.SavePlannedTarget,
  ): PendingTargetPropagation? {
    if (draft == null) return null
    val pending = PendingTargetPropagation(
      sourceSetId = event.setId,
      anchorValue = event.anchorValue,
      reactiveValue = event.reactiveValue,
      leftReactive = event.leftReactive,
      rightReactive = event.rightReactive,
      pinAnchor = event.pinAnchor,
      pinReactive = event.pinReactive,
    )
    return if (resolvePropagationPrompt(draft, pending) != null) pending else null
  }

  fun resolvePropagationPrompt(
    draft: ActiveDraftState,
    pending: PendingTargetPropagation?,
  ): TargetPropagationPromptUi? {
    if (pending == null) return null
    val (source, exercise) = ActiveWorkoutUiMapper.findSetAndExercise(draft, pending.sourceSetId) ?: return null
    if (source.isCompleted) return null

    val effectivePinAnchor = pending.pinAnchor && pending.anchorValue != null
    val effectivePinReactive = pending.pinReactive &&
      (pending.reactiveValue != null || (pending.leftReactive != null && pending.rightReactive != null))
    if (!effectivePinAnchor && !effectivePinReactive) return null

    val remainingCount = exercise.sets.count { target ->
      target.sequenceIndex > source.sequenceIndex &&
        !target.isCompleted &&
        matchesPropagationCategory(source.attributes, target.attributes)
    }
    if (remainingCount <= 0) return null

    val summaryLabel = formatPropagationSummary(
      exercise = exercise,
      source = source,
      pending = pending,
      remainingCount = remainingCount,
    )
    return TargetPropagationPromptUi(
      sourceSetId = pending.sourceSetId,
      remainingCount = remainingCount,
      summaryLabel = summaryLabel,
    )
  }

  private fun projectSet(
    set: ActiveDraftSetItem,
    flags: CanvasInteractionFlags,
    maxCompletedAt: Long,
  ): ActiveDraftSetItem {
    val completeSeq = flags.optimisticCompletedOrder[set.setId]
    if (completeSeq != null && !set.isCompleted) {
      val provisionalCompletedAt = if (maxCompletedAt > 0L) maxCompletedAt + completeSeq else null
      return set.copy(
        isCompleted = true,
        completedAtUtc = provisionalCompletedAt,
        actualAnchor = set.actualAnchor ?: set.plannedAnchor ?: 0.0,
        actualReactive = set.actualReactive ?: set.plannedReactive ?: 0,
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

  private fun matchesPropagationCategory(source: SetAttributes, target: SetAttributes): Boolean = when {
    source.warmup -> target.warmup
    source.dropSet -> target.dropSet && !target.warmup
    else -> !target.warmup && !target.dropSet
  }

  private fun formatPropagationSummary(
    exercise: ActiveDraftExerciseItem,
    source: ActiveDraftSetItem,
    pending: PendingTargetPropagation,
    remainingCount: Int,
  ): String {
    val anchorPart = if (pending.pinAnchor) {
      val anchorVal = pending.anchorValue ?: source.plannedAnchor
      anchorVal?.let {
        if (exercise.bodyweightFraction > 0.0 &&
          exercise.measurementProfile.anchorDimension == AnchorDimension.WEIGHT
        ) {
          UnitFormatters.formatBodyweightAnchorFull(
            rawAnchor = it,
            bodyweightFraction = exercise.bodyweightFraction,
            inputUnit = source.stationSnapshot.inputUnit,
          )
        } else {
          null
        } ?: UnitFormatters.formatAnchorValue(
          rawAnchor = it,
          profile = exercise.measurementProfile,
          inputUnit = source.stationSnapshot.inputUnit,
        )
      }
    } else {
      null
    }
    val reactivePart = if (pending.pinReactive) {
      val leftVal = pending.leftReactive ?: source.plannedReactiveLeft
      val rightVal = pending.rightReactive ?: source.plannedReactiveRight
      val reactiveVal = pending.reactiveValue ?: source.plannedReactive
      when {
        leftVal != null && rightVal != null -> "$leftVal:$rightVal L:R"
        reactiveVal != null && exercise.measurementProfile.reactiveDimension == ReactiveDimension.DURATION ->
          UnitFormatters.formatDurationMmSs(reactiveVal)
        reactiveVal != null -> {
          val unit = SetEntryUiMapper.reactiveUnitLabel(exercise.measurementProfile.reactiveDimension)
          "$reactiveVal $unit"
        }
        else -> null
      }
    } else {
      null
    }
    val valueSummary = listOfNotNull(anchorPart, reactivePart).joinToString(" × ")
    val setNoun = if (remainingCount == 1) "remaining set" else "remaining sets"
    return "Apply $valueSummary to $remainingCount $setNoun?"
  }
}
