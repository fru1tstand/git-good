package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.TimerMode
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.workout.entry.MetricTargetField
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiMapper
import me.fru1t.gitgood.feature.workout.entry.SetMetricEditorModal
import me.fru1t.gitgood.feature.workout.footer.FooterUiState

private const val MODAL_PREVIEW_BG = 0xFF0B0E14

@Preview(name = "Set Metric Editor Pre-Lock Range Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = MODAL_PREVIEW_BG)
@Composable
private fun SetMetricEditorPreLockRangeFoldedPreview() {
  val benchEx = sampleExercise("dx_bench", "ex_bench", "Barbell Bench Press", restSec = 120)
  val benchSet = sampleSet("s_pre", benchEx, 0, false, 85.0, 6)
    .copy(targetReactiveMin = 4, targetReactiveMax = 8)
  val modalState = SetEntryUiMapper.buildMetricEditor(
    set = benchSet,
    exercise = benchEx.copy(sets = listOf(benchSet)),
    isCustomAchievedCompletion = false,
    initialField = MetricTargetField.REACTIVE,
    isEffortLocked = false,
  )
  GitGoodTheme { SetMetricEditorModal(state = modalState, onEvent = {}) }
}

@Preview(name = "Set Metric Editor Post-Lock Shortfall Phone (390dp)", widthDp = 390, heightDp = 760, showBackground = true, backgroundColor = MODAL_PREVIEW_BG)
@Composable
private fun SetMetricEditorPostLockShortfallPhonePreview() {
  val benchEx = sampleExercise("dx_bench", "ex_bench", "Barbell Bench Press", restSec = 120)
  val benchSet = sampleSet("s_post", benchEx, 0, false, 85.0, 8)
  val modalState = SetEntryUiMapper.buildMetricEditor(
    set = benchSet,
    exercise = benchEx.copy(sets = listOf(benchSet)),
    isCustomAchievedCompletion = false,
    initialField = MetricTargetField.REACTIVE,
    isEffortLocked = true,
  ).copy(initialReactiveText = "6")
  GitGoodTheme { SetMetricEditorModal(state = modalState, onEvent = {}) }
}

@Preview(name = "Set Metric Editor Modal (390dp)", widthDp = 390, heightDp = 760, showBackground = true, backgroundColor = MODAL_PREVIEW_BG)
@Composable
private fun SetMetricEditorModalPreview() {
  val benchEx = sampleExercise("dx_bench", "ex_bench", "Barbell Bench Press", restSec = 120)
  val benchSet = sampleSet("s2", benchEx, 1, false, 83.9, 8, attrs = SetAttributes(warmup = true)).copy(isAnchorPinned = true)
  val modalState = SetEntryUiMapper.buildMetricEditor(
    benchSet, benchEx.copy(sets = listOf(benchSet)), false, MetricTargetField.REACTIVE, isEffortLocked = true,
  )
  GitGoodTheme { SetMetricEditorModal(state = modalState, onEvent = {}) }
}

@Preview(name = "Set Metric Editor Unilateral Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = MODAL_PREVIEW_BG)
@Composable
private fun SetMetricEditorUnilateralFoldedPreview() {
  val ex = sampleExercise("dx_curl", "ex_curl", "DB Curl", restSec = 90)
  val uniSet = sampleSet("u1", ex, 0, false, 15.9, 10).copy(isUnilateralSplit = true, plannedReactiveLeft = 10, plannedReactiveRight = 9)
  val modalState = SetEntryUiMapper.buildMetricEditor(
    uniSet, ex.copy(sets = listOf(uniSet)), false, MetricTargetField.LEFT_REACTIVE, isEffortLocked = true,
  )
  GitGoodTheme { SetMetricEditorModal(state = modalState, onEvent = {}) }
}

@Preview(name = "Set Metric Editor BW Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = MODAL_PREVIEW_BG)
@Composable
private fun SetMetricEditorBwFoldedPreview() {
  val station = StationSnapshot(incrementStep = 5.0, largeIncrementStep = 45.0)
  val dipEx = sampleExercise("dx_dip", "ex_dip", "Weighted Dip", restSec = 120, bwRelative = true)
    .copy(stationSnapshot = station)
  val dipSet = sampleSet("d5", dipEx, 0, false, 135.5, 8, attrs = SetAttributes(dropSet = true))
    .copy(stationSnapshot = station, largeIncrementStep = 45.0)
  val modalState = SetEntryUiMapper.buildMetricEditor(
    set = dipSet,
    exercise = dipEx.copy(sets = listOf(dipSet)),
    isCustomAchievedCompletion = false,
    initialField = MetricTargetField.ANCHOR,
    bwEffKg = 80.0,
    isEffortLocked = true,
  )
  GitGoodTheme { SetMetricEditorModal(state = modalState, onEvent = {}) }
}

@Preview(name = "Set Metric Editor Speed Phone (390dp)", widthDp = 390, heightDp = 760, showBackground = true, backgroundColor = MODAL_PREVIEW_BG)
@Composable
private fun SetMetricEditorSpeedPhonePreview() {
  val runEx = sampleExercise("dx_run", "ex_run", "Treadmill Run", restSec = 60)
    .copy(measurementProfile = MeasurementProfile.P06, preferredSpeedUnit = SpeedDisplayUnit.MPH)
  val runSet = sampleSet("s_run", runEx, 0, false, 2.90576, 1200)
  val modalState = SetEntryUiMapper.buildMetricEditor(
    set = runSet,
    exercise = runEx.copy(sets = listOf(runSet)),
    isCustomAchievedCompletion = false,
    initialField = MetricTargetField.ANCHOR,
    isEffortLocked = true,
  )
  GitGoodTheme { SetMetricEditorModal(state = modalState, onEvent = {}) }
}

internal fun workoutPreLockState(): ActiveWorkoutUiState {
  val benchEx = sampleExercise("dx_bench", "ex_bench", "Barbell Bench Press", restSec = 120)
  val rowEx = sampleExercise("dx_row", "ex_row", "Seated Cable Row", restSec = 90)
  val benchSets = listOf(
    sampleSet("pl_w", benchEx, 0, false, 43.1, 8, attrs = SetAttributes(warmup = true)),
    sampleSet("pl_1", benchEx, 1, false, 83.9, 6).copy(targetReactiveMin = 4, targetReactiveMax = 8),
    sampleSet("pl_2", benchEx, 2, false, 83.9, 6).copy(targetReactiveMin = 4, targetReactiveMax = 8),
  )
  val rowSets = listOf(
    sampleSet("pl_3", rowEx, 0, false, 54.4, 10).copy(targetReactiveMin = 8, targetReactiveMax = 12),
    sampleSet("pl_4", rowEx, 1, false, 54.4, 10).copy(isReactivePinned = true),
  )
  val benchFull = benchEx.copy(sets = benchSets)
  val rowFull = rowEx.copy(sets = rowSets)
  return ActiveWorkoutUiState(
    loadState = UiLoadState.Success(
      ActiveWorkoutSuccessContent(
        draftId = "draft_prelock",
        draftState = DraftState.DRAFT,
        copiedFromTemplateName = "Upper A",
        isEffortLocked = false,
        sections = listOf(
          ActiveDraftSectionItem("sec_1", 0, false, listOf(benchFull), emptyList(), benchSets),
          ActiveDraftSectionItem("sec_2", 1, false, listOf(rowFull), emptyList(), rowSets),
        ),
        synergistPreFatigueWarnings = emptyList(),
        missingBodyweightForRelativeExercise = false,
        nextUncompletedSetId = "pl_w",
        completedSetRowsCount = 0,
        totalSetRowsCount = 5,
        showDoneButton = false,
      ),
    ),
    footerState = FooterUiState(
      elapsedFormatted = "00:00",
      timerMode = TimerMode.REST_COUNTDOWN,
      completedSets = 0,
      totalSets = 5,
      isEffortLocked = false,
    ),
  )
}
