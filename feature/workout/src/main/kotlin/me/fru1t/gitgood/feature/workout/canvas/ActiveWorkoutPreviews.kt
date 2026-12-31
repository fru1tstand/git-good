package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftMuscleSlotItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.LiveAdjustmentChip
import me.fru1t.gitgood.core.contracts.workout.SynergistPreFatigueWarning
import me.fru1t.gitgood.core.contracts.workout.TimerMode
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiMapper
import me.fru1t.gitgood.feature.workout.entry.SetMetricEditorModal
import me.fru1t.gitgood.feature.workout.footer.FooterUiState

private const val CANVAS_BG = 0xFF0B0E14

internal class ActiveWorkoutPreviewProvider : PreviewParameterProvider<ActiveWorkoutUiState> {
  override val values: Sequence<ActiveWorkoutUiState> = sequenceOf(
    workoutEmptyState(),
    workoutNormalState(),
    workoutDenseState(),
    workoutPrReadyState(),
  )
}

@Preview(name = "Active Workout States (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun ActiveWorkoutStatesPhonePreview(
  @PreviewParameter(ActiveWorkoutPreviewProvider::class) state: ActiveWorkoutUiState,
) {
  GitGoodTheme { ActiveWorkoutContent(state = state, onEvent = {}) }
}

@Preview(name = "Active Workout Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun ActiveWorkoutFoldedPreview() {
  GitGoodTheme { ActiveWorkoutContent(state = workoutDenseState(), onEvent = {}) }
}

@Preview(name = "Active Workout Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun ActiveWorkoutUnfoldedPreview() {
  GitGoodTheme { ActiveWorkoutContent(state = workoutNormalState(), onEvent = {}) }
}

@Preview(name = "Active Workout PR Ready Folded (344dp)", widthDp = 344, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun ActiveWorkoutPrReadyFoldedPreview() {
  GitGoodTheme { ActiveWorkoutContent(state = workoutPrReadyState(), onEvent = {}) }
}

@Preview(name = "Set Metric Editor Modal (390dp)", widthDp = 390, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun SetMetricEditorModalPreview() {
  val benchEx = sampleExercise("dx_bench", "ex_bench", "Barbell Bench Press", restSec = 120)
  val benchSet = sampleSet("s2", benchEx, 1, false, 83.9, 8, attrs = SetAttributes(warmup = true)).copy(isAnchorPinned = true)
  val modalState = SetEntryUiMapper.buildMetricEditor(
    benchSet, benchEx.copy(sets = listOf(benchSet)), false, me.fru1t.gitgood.feature.workout.entry.MetricTargetField.REACTIVE, isEffortLocked = true,
  )
  GitGoodTheme { SetMetricEditorModal(state = modalState, onEvent = {}) }
}

@Preview(name = "Set Metric Editor Unilateral Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun SetMetricEditorUnilateralFoldedPreview() {
  val ex = sampleExercise("dx_curl", "ex_curl", "DB Curl", restSec = 90)
  val uniSet = sampleSet("u1", ex, 0, false, 15.9, 10).copy(isUnilateralSplit = true, plannedReactiveLeft = 10, plannedReactiveRight = 9)
  val modalState = SetEntryUiMapper.buildMetricEditor(uniSet, ex.copy(sets = listOf(uniSet)), false, me.fru1t.gitgood.feature.workout.entry.MetricTargetField.LEFT_REACTIVE)
  GitGoodTheme { SetMetricEditorModal(state = modalState, onEvent = {}) }
}

@Preview(name = "Set Metric Editor BW Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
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
    initialField = me.fru1t.gitgood.feature.workout.entry.MetricTargetField.ANCHOR,
    bwEffKg = 80.0,
  )
  GitGoodTheme { SetMetricEditorModal(state = modalState, onEvent = {}) }
}

private fun workoutEmptyState(): ActiveWorkoutUiState = ActiveWorkoutUiState(
  loadState = UiLoadState.Empty("Blank workout ready. Add an exercise or muscle slot to begin.", "Add Exercise"),
  isBlankSlateDraft = true,
  footerState = FooterUiState(elapsedFormatted = "01:12", timerMode = TimerMode.REST_COUNTDOWN),
)

private fun workoutNormalState(): ActiveWorkoutUiState {
  val benchEx = sampleExercise("dx_bench", "ex_bench", "Barbell Bench Press", restSec = 120)
  val rowEx = sampleExercise("dx_row", "ex_row", "Seated Cable Row", restSec = 90)
  val benchSets = listOf(
    sampleSet("s1", benchEx, 0, true, 83.9, 8),
    sampleSet("s2", benchEx, 1, false, 83.9, 8),
    sampleSet("s3", benchEx, 2, false, 83.9, 8),
  )
  val rowSets = listOf(sampleSet("s4", rowEx, 0, false, 54.4, 10), sampleSet("s5", rowEx, 1, false, 54.4, 10))
  val benchFull = benchEx.copy(sets = benchSets)
  val rowFull = rowEx.copy(sets = rowSets)
  return ActiveWorkoutUiState(
    loadState = UiLoadState.Success(
      ActiveWorkoutSuccessContent(
        draftId = "draft_1",
        draftState = DraftState.ACTIVE,
        copiedFromTemplateName = "Upper A",
        sections = listOf(
          ActiveDraftSectionItem("sec_1", 0, false, listOf(benchFull), listOf(benchSets[0]), benchSets.drop(1)),
          ActiveDraftSectionItem("sec_2", 1, false, listOf(rowFull), emptyList(), rowSets),
        ),
        unifiedCompletedSets = listOf(CompletedCanvasSetRow("sec_1", benchSets[0], benchFull, false, 0)),
        synergistPreFatigueWarnings = emptyList(),
        missingBodyweightForRelativeExercise = false,
        nextUncompletedSetId = "s2",
        completedSetRowsCount = 1,
        totalSetRowsCount = 5,
        showDoneButton = false,
      ),
    ),
    footerState = FooterUiState(
      elapsedFormatted = "14:28",
      timerMode = TimerMode.REST_COUNTDOWN,
      restRemainingMs = 72_000L,
      restRemainingFormatted = "01:12",
      restDurationFormatted = "02:00",
      completedSets = 1,
      totalSets = 5,
      completedReps = 8,
    ),
  )
}

private fun workoutDenseState(): ActiveWorkoutUiState {
  val curlEx = sampleExercise("dx_curl", "ex_curl", "Incline Dumbbell Curl", restSec = 75)
  val triEx = sampleExercise("dx_tri", "ex_tri", "Cable Rope Pushdown", restSec = 75)
  val dipEx = sampleExercise("dx_dip", "ex_dip", "Weighted Dip", restSec = 120, bwRelative = true)
  val curlDone = sampleSet("d1", curlEx, 0, true, 13.6, 12, prTypes = setOf(PrType.ANCHOR_AT_REACTIVE))
  val triDone = sampleSet("d2", triEx, 0, true, 22.7, 15)
  val curlNext = sampleSet("d3", curlEx, 1, false, 13.6, 10, chip = LiveAdjustmentChip("d3", 15.9, 10, "Strong set 1 — bump +5 lb?"))
    .copy(isAnchorPinned = true)
  val triNext = sampleSet("d4", triEx, 1, false, 24.9, 12)
    .copy(isReactivePinned = true)
  val dipSet = sampleSet("d5", dipEx, 0, false, 11.3, 8, attrs = SetAttributes(dropSet = true))
  val curlFull = curlEx.copy(sets = listOf(curlDone, curlNext), rirFeedback = RirFeedback.HARD)
  val triFull = triEx.copy(sets = listOf(triDone, triNext))
  val dipFull = dipEx.copy(
    preFatigueWarnings = listOf(
      SynergistPreFatigueWarning(MajorMuscleGroup.TRICEPS, 0.62, 0.88, "Triceps fatigued", readinessPct = 36f),
    ),
    sets = listOf(dipSet),
  )
  return ActiveWorkoutUiState(
    loadState = UiLoadState.Success(
      ActiveWorkoutSuccessContent(
        draftId = "draft_dense",
        draftState = DraftState.ACTIVE,
        copiedFromTemplateName = "Upper B Hypertrophy",
        isEffortLocked = true,
        hasManualPins = true,
        sections = listOf(
          ActiveDraftSectionItem("sec_ss", 0, true, listOf(curlFull, triFull), listOf(curlDone, triDone), listOf(curlNext, triNext)),
          ActiveDraftSectionItem("sec_dip", 2, false, listOf(dipFull), emptyList(), listOf(dipSet)),
        ),
        muscleSlots = listOf(ActiveDraftMuscleSlotItem("slot_core", MajorMuscleGroup.CORE, 3, "ex_plank", "Weighted Plank", sortOrder = 1)),
        unifiedCompletedSets = listOf(
          CompletedCanvasSetRow("sec_ss", curlDone, curlFull, true, 0),
          CompletedCanvasSetRow("sec_ss", triDone, triFull, true, 1),
        ),
        finishedExercisesForRir = listOf(curlFull),
        synergistPreFatigueWarnings = emptyList(),
        missingBodyweightForRelativeExercise = true,
        nextUncompletedSetId = "d3",
        completedSetRowsCount = 2,
        totalSetRowsCount = 5,
        showDoneButton = true,
        targetPropagationPrompt = TargetPropagationPromptUi(
          sourceSetId = "d3",
          remainingCount = 2,
          summaryLabel = "Apply 30 lb × 10 reps to 2 remaining sets?",
        ),
      ),
    ),
    footerState = FooterUiState(
      elapsedFormatted = "36:40",
      timerMode = TimerMode.REST_COUNTDOWN,
      restRemainingMs = 45_000L,
      restRemainingFormatted = "00:45",
      restDurationFormatted = "01:15",
      completedExercises = 1,
      completedSets = 2,
      totalSets = 5,
      completedReps = 27,
      hasManualPins = true,
      showDoneButton = true,
      canFinishEarly = true,
    ),
    statusMessage = "Auto-calibrated upcoming target from set 1",
  )
}

private fun workoutPrReadyState(): ActiveWorkoutUiState {
  val squatEx = sampleExercise("dx_sq", "ex_sq", "Back Squat", restSec = 180)
  val p1 = sampleSet("p1", squatEx, 0, true, 102.0, 5, attrs = SetAttributes(warmup = true))
  val p2 = sampleSet("p2", squatEx, 1, true, 124.7, 5, prTypes = setOf(PrType.REACTIVE_AT_ANCHOR))
  val p3 = sampleSet("p3", squatEx, 2, false, 129.3, 4, prTypes = setOf(PrType.ANCHOR_AT_REACTIVE, PrType.REACTIVE_AT_ANCHOR))
  val sets = listOf(p1, p2, p3)
  val full = squatEx.copy(sets = sets, rirFeedback = RirFeedback.HARD)
  return ActiveWorkoutUiState(
    loadState = UiLoadState.Success(
      ActiveWorkoutSuccessContent(
        draftId = "draft_pr",
        draftState = DraftState.ACTIVE,
        copiedFromTemplateName = "Peak Lower A",
        isEffortLocked = true,
        sections = listOf(ActiveDraftSectionItem("sec_sq", 0, false, listOf(full), listOf(p1, p2), listOf(p3))),
        unifiedCompletedSets = listOf(p1, p2).map { CompletedCanvasSetRow("sec_sq", it, full, false, 0) },
        finishedExercisesForRir = listOf(full),
        synergistPreFatigueWarnings = emptyList(),
        missingBodyweightForRelativeExercise = false,
        nextUncompletedSetId = "p3",
        completedSetRowsCount = 2,
        totalSetRowsCount = 3,
        showDoneButton = false,
      ),
    ),
    footerState = FooterUiState(
      elapsedFormatted = "41:18",
      timerMode = TimerMode.REST_COUNTDOWN,
      completedExercises = 0,
      completedSets = 2,
      totalSets = 3,
      completedReps = 10,
      showDoneButton = false,
    ),
  )
}

private fun sampleExercise(draftExId: String, exId: String, name: String, restSec: Int, bwRelative: Boolean = false) =
  ActiveDraftExerciseItem(
    draftExerciseId = draftExId,
    exerciseId = exId,
    exerciseVersionId = "v1_$exId",
    canonicalName = name,
    restSecondsEffective = restSec,
    stationSnapshot = StationSnapshot(),
    measurementProfile = MeasurementProfile.P01,
    bodyweightFraction = if (bwRelative) 1.0 else 0.0,
    sets = emptyList(),
  )

private fun sampleSet(
  id: String,
  ex: ActiveDraftExerciseItem,
  idx: Int,
  done: Boolean,
  anchor: Double,
  reps: Int,
  prTypes: Set<PrType> = emptySet(),
  attrs: SetAttributes = SetAttributes(),
  chip: LiveAdjustmentChip? = null,
) = ActiveDraftSetItem(
  setId = id,
  draftExerciseId = ex.draftExerciseId,
  exerciseId = ex.exerciseId,
  exerciseCanonicalName = ex.canonicalName,
  exerciseVersionId = ex.exerciseVersionId,
  sequenceIndex = idx,
  isCompleted = done,
  plannedAnchor = anchor,
  plannedReactive = reps,
  actualAnchor = if (done) anchor else null,
  actualReactive = if (done) reps else null,
  stationSnapshot = ex.stationSnapshot,
  effectiveLoadPreviewSi = anchor,
  attributes = attrs,
  prTypes = prTypes,
  isPrFlagged = prTypes.isNotEmpty(),
  predictionTier = 2,
  liveAdjustmentChip = chip,
)
