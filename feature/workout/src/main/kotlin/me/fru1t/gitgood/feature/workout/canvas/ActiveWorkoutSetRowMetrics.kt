package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.ReactiveScaling
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.components.WorkoutSetMetricPair

/** Single-line mock-matched Load × Boxed Reactive metric pair with manual-override icons & PR pills. */
@Composable
internal fun SetRowMetricsRow(
  set: ActiveDraftSetItem,
  exercise: ActiveDraftExerciseItem,
  callbacks: WorkoutSetRowCallbacks,
  modifier: Modifier = Modifier,
  isEffortLocked: Boolean = true,
  unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  anchorPopTrigger: Int = 0,
  reactivePopTrigger: Int = 0,
  tagPrefix: String = "workout_set",
) {
  val showingPreLockRange = ActiveWorkoutFormatters.shouldShowPreLockRange(set, isEffortLocked)
  val isTooLight = !showingPreLockRange && !set.isCompleted &&
    set.plannedReactive?.let { ReactiveScaling.isReactiveInfinity(it, exercise.measurementProfile) } == true
  WorkoutSetMetricPair(
    anchorValue = ActiveWorkoutUiMapper.formatAnchorValueOnly(set, exercise, unitSystem),
    anchorUnit = ActiveWorkoutUiMapper.formatAnchorUnitOnly(set, exercise, unitSystem),
    reactiveValue = ActiveWorkoutUiMapper.formatReactiveValueOnly(set, exercise, isEffortLocked),
    reactiveUnit = ActiveWorkoutUiMapper.formatReactiveUnitOnly(set, exercise, isEffortLocked),
    modifier = modifier,
    isAnchorPinned = set.isAnchorPinned,
    isReactivePinned = set.isReactivePinned,
    isAnchorPr = PrType.ANCHOR_AT_REACTIVE in set.prTypes,
    isReactivePr = PrType.REACTIVE_AT_ANCHOR in set.prTypes,
    isUnilateralSplit = set.isUnilateralSplit,
    isTooLightReactive = isTooLight,
    anchorPopTrigger = anchorPopTrigger,
    reactivePopTrigger = reactivePopTrigger,
    anchorModifier = Modifier.testTag("${tagPrefix}_${set.setId}_anchor_metric"),
    reactiveModifier = Modifier.testTag("${tagPrefix}_${set.setId}_reactive_metric"),
    anchorPinDotModifier = Modifier.testTag("${tagPrefix}_${set.setId}_anchor_pin_dot"),
    reactivePinDotModifier = Modifier.testTag("${tagPrefix}_${set.setId}_reactive_pin_dot"),
    anchorPrModifier = Modifier.testTag("${tagPrefix}_${set.setId}_anchor_pr"),
    reactivePrModifier = Modifier.testTag("${tagPrefix}_${set.setId}_reactive_pr"),
    onAnchorClick = { callbacks.onOpenInlineMetricEditor(set.setId, true) },
    onReactiveClick = { callbacks.onOpenInlineMetricEditor(set.setId, false) },
    onReactiveLongClick = { callbacks.onToggleUnilateralSplit(set.setId) },
  )
}
