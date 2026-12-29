package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.model.ReactiveScaling
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.components.WorkoutSetMetricPair

/** Single-line mock-matched Load × Boxed Reactive metric pair with implicit pin amber dots. */
@Composable
internal fun SetRowMetricsRow(
  set: ActiveDraftSetItem,
  exercise: ActiveDraftExerciseItem,
  callbacks: WorkoutSetRowCallbacks,
  modifier: Modifier = Modifier,
  unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  tagPrefix: String = "workout_set",
) {
  val isTooLight = !set.isCompleted &&
    set.plannedReactive?.let { ReactiveScaling.isReactiveInfinity(it, exercise.measurementProfile) } == true
  WorkoutSetMetricPair(
    anchorValue = ActiveWorkoutUiMapper.formatAnchorValueOnly(set, exercise, unitSystem),
    anchorUnit = ActiveWorkoutUiMapper.formatAnchorUnitOnly(set, exercise, unitSystem),
    reactiveValue = ActiveWorkoutUiMapper.formatReactiveValueOnly(set, exercise),
    reactiveUnit = ActiveWorkoutUiMapper.formatReactiveUnitOnly(set, exercise),
    modifier = modifier,
    isAnchorPinned = set.isAnchorPinned,
    isReactivePinned = set.isReactivePinned,
    isUnilateralSplit = set.isUnilateralSplit,
    isTooLightReactive = isTooLight,
    anchorModifier = Modifier.testTag("${tagPrefix}_${set.setId}_anchor_metric"),
    reactiveModifier = Modifier.testTag("${tagPrefix}_${set.setId}_reactive_metric"),
    anchorPinDotModifier = Modifier.testTag("${tagPrefix}_${set.setId}_anchor_pin_dot"),
    reactivePinDotModifier = Modifier.testTag("${tagPrefix}_${set.setId}_reactive_pin_dot"),
    onAnchorClick = { callbacks.onOpenInlineMetricEditor(set.setId, true) },
    onReactiveClick = { callbacks.onOpenInlineMetricEditor(set.setId, false) },
    onReactiveLongClick = { callbacks.onToggleUnilateralSplit(set.setId) },
  )
}
