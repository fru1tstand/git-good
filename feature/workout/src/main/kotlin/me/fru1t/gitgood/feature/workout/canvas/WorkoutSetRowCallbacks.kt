package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.runtime.Immutable
import androidx.compose.ui.semantics.CustomAccessibilityAction
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem

/** Shared callback contract for [ActiveWorkoutSetRow] and [CompletedWorkoutSetRow] across View 5 and View 8. */
@Immutable
data class WorkoutSetRowCallbacks(
  val onCompleteAsPlanned: (setId: String) -> Unit,
  val onUncomplete: (setId: String) -> Unit,
  val onOpenCustomAchieved: (setId: String) -> Unit,
  val onOpenInlineMetricEditor: (setId: String, focusAnchor: Boolean) -> Unit,
  val onOpenAttributes: (setId: String) -> Unit,
  val onToggleUnilateralSplit: (setId: String) -> Unit,
  val onDeleteSet: (setId: String) -> Unit,
  val onApplyLiveAdjustment: (setId: String) -> Unit,
  val onDismissLiveAdjustment: (setId: String) -> Unit,
  val onMoveSet: ((sectionId: String, setId: String, delta: Int) -> Unit)? = null,
  val onExerciseHeaderClick: ((draftExerciseId: String) -> Unit)? = null,
  val onApplyTargetPropagation: () -> Unit = {},
  val onDismissTargetPropagation: () -> Unit = {},
)

/** Adapts View 5 [ActiveWorkoutUiEvent] dispatch to [WorkoutSetRowCallbacks]. */
fun activeWorkoutSetRowCallbacks(
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
): WorkoutSetRowCallbacks = WorkoutSetRowCallbacks(
  onCompleteAsPlanned = { onEvent(ActiveWorkoutUiEvent.CompleteSetAsPlanned(it)) },
  onUncomplete = { onEvent(ActiveWorkoutUiEvent.UncompleteSet(it)) },
  onOpenCustomAchieved = { onEvent(ActiveWorkoutUiEvent.OpenCustomAchievedEntry(it)) },
  onOpenInlineMetricEditor = { setId, focusAnchor ->
    onEvent(ActiveWorkoutUiEvent.OpenInlineMetricEditor(setId, focusAnchor = focusAnchor))
  },
  onOpenAttributes = { onEvent(ActiveWorkoutUiEvent.OpenAttributesPopover(it)) },
  onToggleUnilateralSplit = { onEvent(ActiveWorkoutUiEvent.ToggleUnilateralSplit(it)) },
  onDeleteSet = { onEvent(ActiveWorkoutUiEvent.DeleteSet(it)) },
  onApplyLiveAdjustment = { onEvent(ActiveWorkoutUiEvent.ApplyLiveAdjustmentChip(it)) },
  onDismissLiveAdjustment = { onEvent(ActiveWorkoutUiEvent.DismissLiveAdjustmentChip(it)) },
  onMoveSet = { sectionId, setId, delta -> onEvent(ActiveWorkoutUiEvent.MoveSetRow(sectionId, setId, delta)) },
  onExerciseHeaderClick = { onEvent(ActiveWorkoutUiEvent.ExerciseHeaderClicked(it)) },
  onApplyTargetPropagation = { onEvent(ActiveWorkoutUiEvent.ApplyTargetPropagation) },
  onDismissTargetPropagation = { onEvent(ActiveWorkoutUiEvent.DismissTargetPropagation) },
)

/** TalkBack accessibility custom actions replacing removed `⋮` menu per ADR-016. */
internal fun buildSetRowTalkBackActions(
  sectionId: String,
  set: ActiveDraftSetItem,
  canMoveUp: Boolean,
  canMoveDown: Boolean,
  callbacks: WorkoutSetRowCallbacks,
  isEffortLocked: Boolean = true,
): List<CustomAccessibilityAction> = buildList {
  if (isEffortLocked) {
    add(
      CustomAccessibilityAction("Complete set as planned") {
        callbacks.onCompleteAsPlanned(set.setId)
        true
      },
    )
  }
  add(
    CustomAccessibilityAction("Edit metrics") {
      callbacks.onOpenInlineMetricEditor(set.setId, true)
      true
    },
  )
  add(
    CustomAccessibilityAction("Attributes") {
      callbacks.onOpenAttributes(set.setId)
      true
    },
  )
  add(
    CustomAccessibilityAction(if (set.isUnilateralSplit) "Unsplit L/R" else "Split L/R") {
      callbacks.onToggleUnilateralSplit(set.setId)
      true
    },
  )
  val moveSet = callbacks.onMoveSet
  if (moveSet != null && canMoveUp) {
    add(
      CustomAccessibilityAction("Move set up") {
        moveSet(sectionId, set.setId, -1)
        true
      },
    )
  }
  if (moveSet != null && canMoveDown) {
    add(
      CustomAccessibilityAction("Move set down") {
        moveSet(sectionId, set.setId, 1)
        true
      },
    )
  }
  add(
    CustomAccessibilityAction("Delete set") {
      callbacks.onDeleteSet(set.setId)
      true
    },
  )
}
