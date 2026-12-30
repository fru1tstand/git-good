package me.fru1t.gitgood.feature.debrief.screen

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import me.fru1t.gitgood.core.contracts.debrief.LevelUpEvent
import me.fru1t.gitgood.core.contracts.debrief.LootChestSummary
import me.fru1t.gitgood.core.contracts.debrief.LootItemCategory
import me.fru1t.gitgood.core.contracts.debrief.LootLineItem
import me.fru1t.gitgood.core.contracts.debrief.SubRegionShiftItem
import me.fru1t.gitgood.core.contracts.debrief.SubRegionShiftSummary
import me.fru1t.gitgood.core.contracts.debrief.TemplateCompletionResult
import me.fru1t.gitgood.core.contracts.debrief.TrackXpProgress
import me.fru1t.gitgood.core.contracts.debrief.UnansweredRirItem
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleScaleDelta
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.CalibrationExerciseDiffUi
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiState
import me.fru1t.gitgood.feature.debrief.contract.ExerciseDiffUi
import me.fru1t.gitgood.feature.debrief.contract.MuscleDiffUi
import me.fru1t.gitgood.feature.debrief.contract.MuscleLoadPercentUi
import me.fru1t.gitgood.feature.debrief.contract.MuscleStaminaUsageUi
import me.fru1t.gitgood.feature.debrief.contract.ReferenceReanchorEventUi
import me.fru1t.gitgood.feature.debrief.contract.SkillSubAreaShiftUi
import me.fru1t.gitgood.feature.debrief.contract.SubRegionStaminaUi
import me.fru1t.gitgood.feature.debrief.contract.TemplateDiffKind
import me.fru1t.gitgood.feature.debrief.contract.TemplateDiffLineUi
import me.fru1t.gitgood.feature.debrief.contract.TrackXpProgressUi
import me.fru1t.gitgood.feature.debrief.contract.TrainedMuscleBadgeUi
import me.fru1t.gitgood.feature.debrief.contract.WorkoutDiffUi

private const val CANVAS_BG = 0xFF0B0E14

internal class DebriefPreviewProvider : PreviewParameterProvider<DebriefUiState> {
  override val values: Sequence<DebriefUiState> = sequenceOf(
    debriefEmptyState(),
    debriefNormalPendingState(),
    debriefDenseFinalizedState(),
    debriefPrReadyState(),
    debriefLootboxState(),
  )
}

@Preview(name = "Debrief States (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun DebriefStatesPhonePreview(
  @PreviewParameter(DebriefPreviewProvider::class) state: DebriefUiState,
) {
  GitGoodTheme { DebriefScreen(state = state, onEvent = {}) }
}

@Preview(name = "Debrief Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun DebriefFoldedPreview() {
  GitGoodTheme { DebriefScreen(state = debriefDenseFinalizedState(), onEvent = {}) }
}

@Preview(name = "Debrief Pending Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun DebriefPendingFoldedPreview() {
  GitGoodTheme { DebriefScreen(state = debriefNormalPendingState(), onEvent = {}) }
}

@Preview(name = "Debrief Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun DebriefUnfoldedPreview() {
  GitGoodTheme { DebriefScreen(state = debriefPrReadyState(), onEvent = {}) }
}

@Preview(name = "Debrief Lootbox Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun DebriefLootboxFoldedPreview() {
  GitGoodTheme { DebriefScreen(state = debriefLootboxState(), onEvent = {}) }
}

private fun debriefEmptyState(): DebriefUiState = DebriefUiState(
  loadState = UiLoadState.Empty("Commit segment not found.", "Done"),
)

private fun debriefNormalPendingState(): DebriefUiState = DebriefUiState(
  loadState = UiLoadState.Success(
    baseDebriefContent(FinalizationStatus.PENDING_DEBRIEF, DebriefLaunchMode.LIVE, lootboxOpened = false).copy(
      unansweredRirExercises = listOf(
        UnansweredRirItem("ce_1", "ex_bench", "Barbell Bench Press", null, 3, RirFeedback.MODERATE),
        UnansweredRirItem("ce_2", "ex_row", "Seated Cable Row", null, 3, null),
      ),
      overallSentiment = WorkoutSentiment.GOOD,
      updateTemplateRequested = true,
      canUpdateTemplate = true,
      templateDiffPreviewLines = listOf(
        TemplateDiffLineUi(TemplateDiffKind.ADDED, "Barbell Bench Press (+1 working set)"),
        TemplateDiffLineUi(TemplateDiffKind.MODIFIED, "Seated Cable Row target refreshed"),
      ),
    ),
  ),
)

private fun debriefDenseFinalizedState(): DebriefUiState = DebriefUiState(
  loadState = UiLoadState.Success(
    baseDebriefContent(FinalizationStatus.FINALIZED, DebriefLaunchMode.LIVE, lootboxOpened = true).copy(
      totalSegmentsInCommit = 2,
      availableSegmentIds = listOf("seg_1", "seg_2"),
      overallSentiment = WorkoutSentiment.GREAT,
      debriefNote = "Consistent bar speed through all working sets.",
      workoutDiff = sampleWorkoutDiff(includePrs = false),
      muscleLoadPercents = sampleMuscleLoads(capacityHigh = false),
      muscleStaminaItems = sampleStaminaItems(capacityHigh = false),
      cycleBadgeLabel = "Cycle 2/4",
      systemicRatioLabel = "1.08× baseline",
      templateCompletion = TemplateCompletionResult("tpl_upper_a", "Upper A", TemplateCompletionStatus.COMPLETE, "br_alpha", "cy_01", true, false, false, 2, 4),
      subRegionShift = SubRegionShiftSummary(
        beforeL1Error = 0.14,
        afterL1Error = 0.10,
        items = listOf(
          SubRegionShiftItem(MuscleSubRegion.MID_CHEST, 0.42, 0.45, 0.45),
          SubRegionShiftItem(MuscleSubRegion.LATS, 0.36, 0.40, 0.40),
        ),
      ),
      lootChest = sampleLootSummary(total = 215, includeLevelUp = false),
      seasonLabel = "Season: S2026Q4",
      seasonTrackProgress = TrackXpProgressUi(12, 12, 0.48f, 0.91f, 455, 500, false),
      lifetimeTrackProgress = TrackXpProgressUi(28, 28, 0.61f, 0.72f, 1435, 2000, false),
      seasonXpProgressBefore = 0.48f,
      seasonXpProgressAfter = 0.91f,
      lifetimeXpProgressAfter = 0.72f,
      calibrationDiffItems = listOf(
        CalibrationExerciseDiffUi("ex_bench", "Barbell Bench Press", "", "0.080", "0.082", "±15%", listOf(MuscleScaleDelta(MajorMuscleGroup.CHEST, 1.01, 1.04)), 0.080, 0.082, "+0.002"),
      ),
      reanchorEvents = listOf(ReferenceReanchorEventUi(MajorMuscleGroup.CHEST, "Machine Chest Press", "Barbell Bench Press")),
    ),
  ),
)

private fun debriefPrReadyState(): DebriefUiState = DebriefUiState(
  loadState = UiLoadState.Success(
    baseDebriefContent(FinalizationStatus.FINALIZED, DebriefLaunchMode.LIVE, lootboxOpened = true).copy(
      overallSentiment = WorkoutSentiment.GREAT,
      workoutDiff = sampleWorkoutDiff(includePrs = true),
      muscleLoadPercents = sampleMuscleLoads(capacityHigh = true),
      muscleStaminaItems = sampleStaminaItems(capacityHigh = true),
      cycleBadgeLabel = "Cycle 3/4",
      systemicRatioLabel = "1.22× baseline",
      capacityHighMuscles = listOf(MajorMuscleGroup.CHEST),
      lootChest = sampleLootSummary(total = 340, includeLevelUp = true),
      seasonLabel = "Season: S2026Q4",
      seasonTrackProgress = TrackXpProgressUi(12, 13, 0.88f, 0.16f, 88, 550, true),
      lifetimeTrackProgress = TrackXpProgressUi(28, 28, 0.70f, 0.88f, 1750, 2000, false),
      seasonXpProgressBefore = 0.88f,
      seasonXpProgressAfter = 0.16f,
      lifetimeXpProgressAfter = 0.88f,
    ),
  ),
)

private fun debriefLootboxState(): DebriefUiState = DebriefUiState(
  loadState = UiLoadState.Success(
    baseDebriefContent(FinalizationStatus.FINALIZED, DebriefLaunchMode.PENDING_LOOTBOX, lootboxOpened = false).copy(
      workoutDiff = sampleWorkoutDiff(includePrs = true),
      muscleLoadPercents = sampleMuscleLoads(capacityHigh = true),
      muscleStaminaItems = sampleStaminaItems(capacityHigh = true),
      lootChest = sampleLootSummary(total = 285, includeLevelUp = true),
      seasonLabel = "Season: S2026Q4",
      seasonTrackProgress = TrackXpProgressUi(12, 13, 0.84f, 0.15f, 80, 550, true),
      lifetimeTrackProgress = TrackXpProgressUi(28, 28, 0.66f, 0.80f, 1605, 2000, false),
    ),
  ),
)

private fun baseDebriefContent(
  status: FinalizationStatus,
  launchMode: DebriefLaunchMode,
  lootboxOpened: Boolean,
): DebriefContent = DebriefContent(
  commitId = "cm_preview",
  segmentId = "seg_1",
  segmentDisplayNumber = 1,
  totalSegmentsInCommit = 1,
  availableSegmentIds = listOf("seg_1"),
  localDateLabel = "Wed · Mar 18, 2026",
  originType = OriginType.TEMPLATE,
  launchMode = launchMode,
  finalizationStatus = status,
  lootboxOpened = lootboxOpened,
  elapsedDurationLabel = "46:12",
  workingSetsCount = 12,
  totalCompletedReps = 96,
  isSoleZeroRepCommit = false,
  workoutTemplateName = "Upper A",
  dataLabFact = "Moved ~18.4 grand pianos worth of effective tonnage.",
  dataLabFacts = listOf("Moved ~18.4 grand pianos worth of effective tonnage.", "Upper-body balance tightened by 4.0% across 42 days."),
  nonagonBeforeScores = MajorMuscleGroup.entries.associateWith { it.defaultNonagonShare.toFloat() },
  nonagonAfterScores = MajorMuscleGroup.entries.associateWith { m ->
    if (m == MajorMuscleGroup.CHEST || m == MajorMuscleGroup.BACK) (m.defaultNonagonShare.toFloat() * 1.25f)
    else m.defaultNonagonShare.toFloat()
  },
  nonagonTargetShares = MajorMuscleGroup.entries.associateWith { it.defaultNonagonShare.toFloat() },
  trainedMuscleBadges = listOf(
    TrainedMuscleBadgeUi(
      MajorMuscleGroup.CHEST, 13, 28, "+82 XP", "78", 54f, 0.82f, true, true,
      seasonalLevelBefore = 12, lifetimeLevelBefore = 28, beforeProgressFraction = 0.56f,
      subAreaShifts = listOf(
        SkillSubAreaShiftUi("Mid Chest", 42, 45, "+3%", true, deltaPct = 3),
        SkillSubAreaShiftUi("Upper Chest", 31, 30, "−1%", false, deltaPct = -1),
        SkillSubAreaShiftUi("Lower Chest", 27, 25, "−2%", false, deltaPct = -2),
      ),
    ),
    TrainedMuscleBadgeUi(
      MajorMuscleGroup.BACK, 12, 26, "+64 XP", "74", 60f, 0.68f,
      seasonalLevelBefore = 12, beforeProgressFraction = 0.46f,
      subAreaShifts = listOf(
        SkillSubAreaShiftUi("Lats", 36, 40, "+4%", true, deltaPct = 4),
        SkillSubAreaShiftUi("Upper Back", 30, 29, "−1%", false, deltaPct = -1),
        SkillSubAreaShiftUi("Traps", 20, 19, "−1%", false, deltaPct = -1),
        SkillSubAreaShiftUi("Lower Back", 14, 12, "−2%", false, deltaPct = -2),
      ),
    ),
    TrainedMuscleBadgeUi(MajorMuscleGroup.TRICEPS, 10, 21, "+32 XP", "66", 70f, 0.55f, false, false, 10, 21, 0.39f),
  ),
)

private fun sampleWorkoutDiff(includePrs: Boolean): WorkoutDiffUi = WorkoutDiffUi(
  exerciseDiffs = listOf(
    ExerciseDiffUi("ex_bench", "Barbell Bench Press", MajorMuscleGroup.CHEST, "4,440 lb", "4,120 lb", "+320 lb", "185 lb × 8", if (includePrs) setOf(PrType.ESTIMATED_MAX, PrType.ANCHOR_AT_REACTIVE) else emptySet(), 7.8),
    ExerciseDiffUi("ex_row", "Seated Cable Row", MajorMuscleGroup.BACK, "3,600 lb", "3,520 lb", "+80 lb", "120 lb × 10", volumeDeltaPct = 2.3),
  ),
  muscleDiffs = listOf(
    MuscleDiffUi(MajorMuscleGroup.CHEST, "2,010", "1,860", "+8%"),
    MuscleDiffUi(MajorMuscleGroup.BACK, "1,640", "1,600", "+3%"),
  ),
  totalEffectiveTonnageLabel = "8,040 lb",
  totalWorkingSets = 12,
)

private fun sampleMuscleLoads(capacityHigh: Boolean): List<MuscleLoadPercentUi> = listOf(
  MuscleLoadPercentUi(MajorMuscleGroup.CHEST, "2,010", "1,750", if (capacityHigh) "115%" else "104%", capacityHigh, if (capacityHigh) 115f else 104f, 88f, 44f),
  MuscleLoadPercentUi(MajorMuscleGroup.BACK, "1,640", "1,600", "103%", false, 103f, 84f, 52f),
  MuscleLoadPercentUi(MajorMuscleGroup.TRICEPS, "880", "900", "98%", false, 98f, 90f, 60f),
)

private fun sampleStaminaItems(capacityHigh: Boolean): List<MuscleStaminaUsageUi> = listOf(
  MuscleStaminaUsageUi(
    MajorMuscleGroup.CHEST, 88, if (capacityHigh) 44 else 54, if (capacityHigh) 44 else 34, capacityHigh,
    listOf(SubRegionStaminaUi(MuscleSubRegion.MID_CHEST, "Mid Chest", 90, 48, 42), SubRegionStaminaUi(MuscleSubRegion.UPPER_CHEST, "Upper Chest", 84, 58, 26)),
  ),
  MuscleStaminaUsageUi(MajorMuscleGroup.BACK, 84, 52, 32, subRegions = listOf(SubRegionStaminaUi(MuscleSubRegion.LATS, "Lats", 86, 50, 36))),
)

private fun sampleLootSummary(total: Int, includeLevelUp: Boolean): LootChestSummary = LootChestSummary(
  totalXpDelta = total,
  bucketA = listOf(
    LootLineItem("Chest Base Stimulus", 82, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.BASE_STIMULUS, "4 working sets · Barbell Bench Press"),
    LootLineItem("Back Base Stimulus", 64, XpBucket.A, MajorMuscleGroup.BACK, LootItemCategory.BASE_STIMULUS, "4 working sets · Seated Cable Row"),
    LootLineItem("Bench Press Estimated Max PR!", 45, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.CRIT_PR, "Overload & PR Crit"),
  ),
  bucketB = listOf(
    LootLineItem("Template Complete", 50, XpBucket.B, null, LootItemCategory.TEMPLATE_COMPLETION, "Upper A completed"),
    LootLineItem("Streak Consistency", 44, XpBucket.B, null, LootItemCategory.STREAK, "Daily training cadence"),
  ),
  levelUps = if (includeLevelUp) listOf(LevelUpEvent(LevelTrack.SEASONAL_ATHLETE, null, 12, 13)) else emptyList(),
  unlockedAchievements = if (includeLevelUp) listOf(AchievementId.FIRST_PR) else emptyList(),
  seasonAthleteProgress = TrackXpProgress(
    12, if (includeLevelUp) 13 else 12, if (includeLevelUp) 440 else 240, 500, if (includeLevelUp) 88 else 455, if (includeLevelUp) 550 else 500,
  ),
  lifetimeAthleteProgress = TrackXpProgress(28, 28, 1220, 2000, 1220 + total, 2000),
)
