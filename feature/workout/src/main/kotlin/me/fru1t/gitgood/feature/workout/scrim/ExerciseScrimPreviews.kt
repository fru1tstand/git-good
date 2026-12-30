package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.LiveAdjustmentChip
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val CANVAS_BG = 0xFF0B0E14

internal class ExerciseScrimPreviewProvider : PreviewParameterProvider<ExerciseScrimUiState> {
  override val values: Sequence<ExerciseScrimUiState> = sequenceOf(
    scrimEmptyState(),
    scrimNormalState(),
    scrimDenseState(),
  )
}

@Preview(name = "Exercise Scrim States (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun ExerciseScrimStatesPhonePreview(
  @PreviewParameter(ExerciseScrimPreviewProvider::class) state: ExerciseScrimUiState,
) {
  GitGoodTheme {
    ExerciseScrimScreenContent(state = state, onEvent = {})
  }
}

@Preview(name = "Exercise Scrim Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun ExerciseScrimFoldedPreview() {
  GitGoodTheme {
    ExerciseScrimScreenContent(state = scrimDenseState(), onEvent = {})
  }
}

@Preview(name = "Exercise Scrim Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun ExerciseScrimUnfoldedPreview() {
  GitGoodTheme {
    ExerciseScrimScreenContent(state = scrimNormalState(), onEvent = {})
  }
}

private fun scrimEmptyState(): ExerciseScrimUiState = ExerciseScrimUiState(
  loadState = UiLoadState.Empty(
    message = "Exercise context unavailable.",
    actionLabel = "Close",
  ),
)

private fun scrimNormalState(): ExerciseScrimUiState = ExerciseScrimUiState(
  loadState = UiLoadState.Success(
    sampleScrimContent(
      title = "Barbell Bench Press",
      customSlot = null,
      banner = null,
      showHistory = true,
      includeLiveAdj = false,
      tierLabel = "Tier 2",
      sessionCount = 12,
    ),
  ),
)

private fun scrimDenseState(): ExerciseScrimUiState = ExerciseScrimUiState(
  loadState = UiLoadState.Success(
    sampleScrimContent(
      title = "Incline Dumbbell Press",
      customSlot = "Upper Chest Slot",
      banner = "Set deleted — tap Undo to restore",
      showHistory = true,
      includeLiveAdj = true,
      tierLabel = "Tier 2 · Calibrated",
      sessionCount = 18,
    ).copy(
      versionHistoryExpanded = true,
      showAllProjectionPoints = true,
      manualAnchorInput = "70",
      manualReactiveInput = "8",
      isAddSetEnabled = true,
      isBodyweightRelative = false,
    ),
  ),
)

private fun sampleScrimContent(
  title: String,
  customSlot: String?,
  banner: String?,
  showHistory: Boolean,
  includeLiveAdj: Boolean,
  tierLabel: String,
  sessionCount: Int,
): ExerciseScrimContent {
  val station = StationSnapshot(presetName = "Rack A")
  val draftSets = listOf(
    ActiveDraftSetItem(
      setId = "s1",
      draftExerciseId = "dx_preview",
      exerciseId = "ex_preview",
      exerciseCanonicalName = title,
      exerciseVersionId = "v2",
      sequenceIndex = 0,
      isCompleted = true,
      plannedAnchor = 185.0,
      plannedReactive = 8,
      actualAnchor = 185.0,
      actualReactive = 8,
      stationSnapshot = station,
      effectiveLoadPreviewSi = 83.9,
    ),
    ActiveDraftSetItem(
      setId = "s2",
      draftExerciseId = "dx_preview",
      exerciseId = "ex_preview",
      exerciseCanonicalName = title,
      exerciseVersionId = "v2",
      sequenceIndex = 1,
      isCompleted = false,
      plannedAnchor = 185.0,
      plannedReactive = 8,
      isUnilateralSplit = includeLiveAdj,
      plannedReactiveLeft = if (includeLiveAdj) 8 else null,
      plannedReactiveRight = if (includeLiveAdj) 7 else null,
      stationSnapshot = station,
      effectiveLoadPreviewSi = 83.9,
      attributes = SetAttributes(dropSet = includeLiveAdj),
      prTypes = if (includeLiveAdj) setOf(PrType.ANCHOR_AT_REACTIVE) else emptySet(),
      isPrFlagged = includeLiveAdj,
      liveAdjustmentChip = if (includeLiveAdj) {
        LiveAdjustmentChip("s2", 190.0, 7, "Strong set 1 velocity")
      } else {
        null
      },
    ),
  )
  val exerciseItem = ActiveDraftExerciseItem(
    draftExerciseId = "dx_preview",
    exerciseId = "ex_preview",
    exerciseVersionId = "v2",
    canonicalName = title,
    customSectionTitle = customSlot,
    setupNotes = "Bench pin 3, feet tucked, controlled 2s eccentric.",
    restSecondsEffective = 120,
    restSecondsOverride = 120,
    stationSnapshot = station,
    measurementProfile = MeasurementProfile.P01,
    sets = draftSets,
  )
  return ExerciseScrimContent(
    draftExerciseId = "dx_preview",
    exerciseId = "ex_preview",
    title = title,
    customSectionTitle = customSlot,
    draftRestSeconds = 120,
    restLabel = "2:00",
    stationLabel = "Rack A · Combined Bilateral · 1x · LB",
    stationSnapshot = station,
    setupNotesInput = "Bench pin 3, feet tucked, controlled 2s eccentric.",
    isCutShort = false,
    isBodyweightRelative = false,
    missingBodyweight = false,
    bwEffLabel = "176.0 lb",
    exerciseItem = exerciseItem,
    unitSystem = UnitSystem.IMPERIAL,
    todayDraftSets = draftSets,
    todaySets = listOf(
      ScrimTodaySetUi(
        setId = "s1",
        displayNumber = 1,
        isCompleted = true,
        anchorLabel = "185 lb",
        reactiveLabel = "8 reps",
        anchorValueText = "185",
        anchorUnitText = "lb",
        reactiveValueText = "8",
        reactiveUnitText = "reps",
        achievedBoxLabel = "✓ 8",
        effectiveLoadLabel = "83.9 kg",
        rawAnchorValue = 185.0,
        rawReactiveValue = 8,
        isUnilateralSplit = false,
        leftReactive = null,
        rightReactive = null,
        tagsLabel = "",
        liveAdjustmentLabel = null,
        liveAdjustmentReason = null,
      ),
      ScrimTodaySetUi(
        setId = "s2",
        displayNumber = 2,
        isCompleted = false,
        anchorLabel = "185 lb",
        reactiveLabel = "8 reps",
        anchorValueText = "185",
        anchorUnitText = "lb",
        reactiveValueText = if (includeLiveAdj) "8:7" else "8",
        reactiveUnitText = if (includeLiveAdj) "L:R" else "reps",
        achievedBoxLabel = if (includeLiveAdj) "8:7" else "8",
        isPrFlagged = includeLiveAdj,
        effectiveLoadLabel = "83.9 kg",
        rawAnchorValue = 185.0,
        rawReactiveValue = 8,
        isUnilateralSplit = includeLiveAdj,
        leftReactive = if (includeLiveAdj) 8 else null,
        rightReactive = if (includeLiveAdj) 7 else null,
        tagsLabel = if (includeLiveAdj) "[D]" else "",
        attributes = SetAttributes(dropSet = includeLiveAdj),
        liveAdjustmentLabel = if (includeLiveAdj) "→ 190 × 7" else null,
        liveAdjustmentReason = if (includeLiveAdj) "Strong set 1 velocity" else null,
      ),
    ),
    quickAddPills = listOf(
      ScrimQuickAddPillUi(
        type = QuickAddPillType.WARMUP_SINGLE,
        label = "Warm-up",
        previewSummary = "135 lb × 8r",
        enabled = true,
        visible = true,
        anchorValue = "135",
        anchorUnit = "lb",
        reactiveValue = "8",
        reactiveUnit = "reps",
        isWarmup = true,
      ),
      ScrimQuickAddPillUi(
        type = QuickAddPillType.STRENGTH,
        label = "Strength",
        previewSummary = "195 lb × 5r",
        enabled = true,
        visible = true,
        anchorValue = "195",
        anchorUnit = "lb",
        reactiveValue = "5",
        reactiveUnit = "reps",
      ),
      ScrimQuickAddPillUi(
        type = QuickAddPillType.LAST_SET,
        label = "Repeat",
        previewSummary = "185 lb × 8r",
        enabled = true,
        visible = true,
        anchorValue = "185",
        anchorUnit = "lb",
        reactiveValue = "8",
        reactiveUnit = "reps",
      ),
    ),
    showTier0Notice = false,
    ghostPreview = ScrimGhostPreviewUi(
      suggestedTargetLabel = "185 lb × 9",
      overloadDeltaLabel = "+2.4%",
      fatigueLabel = "0.94x",
      tierLabel = tierLabel,
    ),
    availablePinnedTuples = listOf(
      ScrimPinnedTupleOption("", "Default"),
      ScrimPinnedTupleOption("incline:30", "30° Incline"),
    ),
    selectedPinnedTupleKey = "",
    projectionCurve = listOf(
      ScrimProjectionRowUi(5, "205 lb", 93.0),
      ScrimProjectionRowUi(8, "185 lb", 83.9),
      ScrimProjectionRowUi(10, "172 lb", 78.0),
      ScrimProjectionRowUi(12, "160 lb", 72.6),
    ),
    todayScatterPoints = listOf(
      ScrimScatterPointUi(1, 8, "185 lb", true, 83.9),
      ScrimScatterPointUi(2, 8, "185 lb", false, 83.9),
    ),
    multiDayHistory = if (showHistory) {
      listOf(
        ScrimHistoryDayUi(
          commitId = "cm_1",
          dateLabel = "Mar 11",
          sets = listOf(
            ScrimHistorySetUi(0, "180 lb × 8", "81.6 kg", ""),
            ScrimHistorySetUi(1, "180 lb × 7", "81.6 kg", "F"),
          ),
        ),
      )
    } else {
      emptyList()
    },
    prTable = listOf(
      ScrimPrRowUi("5RM", "205 lb", "93.0 kg", "Feb 26"),
      ScrimPrRowUi("8RM", "185 lb", "83.9 kg", "Mar 18"),
    ),
    est1RmTrend = listOf(
      ScrimTrendRowUi("Feb 18", "218 lb"),
      ScrimTrendRowUi("Mar 04", "224 lb"),
      ScrimTrendRowUi("Mar 18", "230 lb"),
    ),
    volumeTrend = listOf(
      ScrimTrendRowUi("Feb 18", "4,120 lb"),
      ScrimTrendRowUi("Mar 04", "4,380 lb"),
      ScrimTrendRowUi("Mar 18", "4,440 lb"),
    ),
    calibrationCard = ScrimCalibrationUi(
      primarySemLabel = "1.04",
      muscleScalesSummary = "Chest 1.04 · Tri 0.98",
      decayKeLabel = "0.082",
      msiSummary = "Chest 1.12",
      tierLabel = tierLabel,
      sessionCount = sessionCount,
      clampBandLabel = "±15%",
    ),
    versionHistory = listOf(
      ScrimVersionUi("v2", 2, 1.05, "Chest 1.0 · Tri 0.4 · Shld 0.3", 1_772_000_000L),
      ScrimVersionUi("v1", 1, 1.00, "Chest 1.0 · Tri 0.35", 1_770_000_000L),
    ),
    bannerMessage = banner,
  )
}
