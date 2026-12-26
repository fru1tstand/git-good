package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.ui.components.WorkoutSetMetricPair

/** Single-line mock-matched Load × Boxed Reactive metric pair with implicit pin amber dots. */
@Composable
internal fun SetRowMetricsRow(
  set: ActiveDraftSetItem,
  exercise: ActiveDraftExerciseItem,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val isTooLight = !set.isCompleted && (set.plannedReactive ?: 0) > 30
  WorkoutSetMetricPair(
    anchorValue = ActiveWorkoutUiMapper.formatAnchorValueOnly(set),
    anchorUnit = ActiveWorkoutUiMapper.formatAnchorUnitOnly(set, exercise),
    reactiveValue = ActiveWorkoutUiMapper.formatReactiveValueOnly(set),
    reactiveUnit = ActiveWorkoutUiMapper.formatReactiveUnitOnly(set, exercise),
    modifier = modifier,
    isAnchorPinned = set.isAnchorPinned,
    isReactivePinned = set.isReactivePinned,
    isUnilateralSplit = set.isUnilateralSplit,
    isTooLightReactive = isTooLight,
    anchorModifier = Modifier.testTag("workout_set_${set.setId}_anchor_metric"),
    reactiveModifier = Modifier.testTag("workout_set_${set.setId}_reactive_metric"),
    anchorPinDotModifier = Modifier.testTag("workout_set_${set.setId}_anchor_pin_dot"),
    reactivePinDotModifier = Modifier.testTag("workout_set_${set.setId}_reactive_pin_dot"),
    onAnchorClick = {
      onEvent(ActiveWorkoutUiEvent.OpenInlineMetricEditor(set.setId, focusAnchor = true))
    },
    onReactiveClick = {
      onEvent(ActiveWorkoutUiEvent.OpenInlineMetricEditor(set.setId, focusAnchor = false))
    },
    onReactiveLongClick = {
      onEvent(ActiveWorkoutUiEvent.ToggleUnilateralSplit(set.setId))
    },
  )
}
