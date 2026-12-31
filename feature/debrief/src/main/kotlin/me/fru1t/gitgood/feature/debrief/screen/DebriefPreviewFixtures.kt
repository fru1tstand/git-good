package me.fru1t.gitgood.feature.debrief.screen

import kotlin.math.pow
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
import me.fru1t.gitgood.core.ui.components.CurveAxisTick
import me.fru1t.gitgood.core.ui.components.CurvePlotPoint
import me.fru1t.gitgood.core.ui.components.CurveScatterPoint
import me.fru1t.gitgood.core.ui.components.CurveScatterStyle
import me.fru1t.gitgood.core.ui.components.PredictionCurveChartData
import me.fru1t.gitgood.feature.debrief.contract.CalibrationExerciseDiffUi
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiState
import me.fru1t.gitgood.feature.debrief.contract.ExerciseDiffUi
import me.fru1t.gitgood.feature.debrief.contract.ExercisePredictionCurveUi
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

/** Synthetic preview fixture builders for [DebriefPreviews]. */
internal object DebriefPreviewFixtures {

  private val repTicks = listOf(1, 5, 10, 15, 20, 30).map { CurveAxisTick(it.toFloat(), it.toString()) }

  fun emptyState(): DebriefUiState =
    DebriefUiState(loadState = UiLoadState.Empty("Commit segment not found.", "Done"))

  fun normalPendingState(): DebriefUiState = DebriefUiState(
    loadState = UiLoadState.Success(
      baseContent(FinalizationStatus.PENDING_DEBRIEF, DebriefLaunchMode.LIVE, lootboxOpened = false).copy(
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

  fun denseFinalizedState(): DebriefUiState = DebriefUiState(loadState = UiLoadState.Success(denseFinalizedContent()))

  fun denseFinalizedContent(): DebriefContent =
    baseContent(FinalizationStatus.FINALIZED, DebriefLaunchMode.LIVE, lootboxOpened = true).copy(
      totalSegmentsInCommit = 2,
      availableSegmentIds = listOf("seg_1", "seg_2"),
      overallSentiment = WorkoutSentiment.GREAT,
      debriefNote = "Consistent bar speed through all working sets.",
      workoutDiff = sampleWorkoutDiff(includePrs = true),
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
      calibrationDiffItems = sampleCalibrationItems(),
      reanchorEvents = listOf(ReferenceReanchorEventUi(MajorMuscleGroup.CHEST, "Machine Chest Press", "Barbell Bench Press")),
    )

  fun prReadyState(): DebriefUiState = DebriefUiState(
    loadState = UiLoadState.Success(
      baseContent(FinalizationStatus.FINALIZED, DebriefLaunchMode.LIVE, lootboxOpened = true).copy(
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
        calibrationDiffItems = sampleCalibrationItems(),
      ),
    ),
  )

  fun lootboxState(): DebriefUiState = DebriefUiState(
    loadState = UiLoadState.Success(
      baseContent(FinalizationStatus.FINALIZED, DebriefLaunchMode.PENDING_LOOTBOX, lootboxOpened = false).copy(
        workoutDiff = sampleWorkoutDiff(includePrs = true),
        muscleLoadPercents = sampleMuscleLoads(capacityHigh = true),
        muscleStaminaItems = sampleStaminaItems(capacityHigh = true),
        lootChest = sampleLootSummary(total = 285, includeLevelUp = true),
        seasonLabel = "Season: S2026Q4",
        seasonTrackProgress = TrackXpProgressUi(12, 13, 0.84f, 0.15f, 80, 550, true),
        lifetimeTrackProgress = TrackXpProgressUi(28, 28, 0.66f, 0.80f, 1605, 2000, false),
        calibrationDiffItems = sampleCalibrationItems(),
      ),
    ),
  )

  private fun baseContent(status: FinalizationStatus, launchMode: DebriefLaunchMode, lootboxOpened: Boolean): DebriefContent =
    DebriefContent(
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
          MajorMuscleGroup.CHEST, 13, 28, "+82 XP", "78", 54f, 0.82f, true, true, 12, 28, 0.56f,
          subAreaShifts = listOf(
            SkillSubAreaShiftUi("Mid Chest", 42, 45, "+3%", true, deltaPct = 3),
            SkillSubAreaShiftUi("Upper Chest", 31, 30, "−1%", false, deltaPct = -1),
          ),
        ),
        TrainedMuscleBadgeUi(
          MajorMuscleGroup.BACK, 12, 26, "+64 XP", "74", 60f, 0.68f,
          seasonalLevelBefore = 12, beforeProgressFraction = 0.46f,
          subAreaShifts = listOf(SkillSubAreaShiftUi("Lats", 36, 40, "+4%", true, deltaPct = 4)),
        ),
      ),
    )

  private fun sampleWorkoutDiff(includePrs: Boolean): WorkoutDiffUi = WorkoutDiffUi(
    exerciseDiffs = listOf(
      ExerciseDiffUi(
        "ex_bench", "Barbell Bench Press", MajorMuscleGroup.CHEST, "4,440 lb", "4,120 lb", "+7.8%", "185 lb × 8",
        if (includePrs) setOf(PrType.ESTIMATED_MAX, PrType.ANCHOR_AT_REACTIVE) else emptySet(), 7.8,
        predictionCurve = sampleMultiSessionCurve(),
      ),
      ExerciseDiffUi(
        "ex_dip", "Weighted Dip", MajorMuscleGroup.CHEST, "3,600 lb", null, null, "BW + 35 lb × 8",
        predictionCurve = sampleSessionOneBwCurve(),
      ),
    ),
    muscleDiffs = listOf(MuscleDiffUi(MajorMuscleGroup.CHEST, "2,010", "1,860", "+8%"), MuscleDiffUi(MajorMuscleGroup.BACK, "1,640", "1,600", "+3%")),
    totalEffectiveTonnageLabel = "8,040 lb",
    totalWorkingSets = 8,
  )

  private fun sampleMultiSessionCurve(): ExercisePredictionCurveUi {
    val prior = (1..30).map { r -> CurvePlotPoint(r.toFloat(), (252.0 * r.toDouble().pow(-0.185)).toFloat()) }
    val updated = (1..30).map { r -> CurvePlotPoint(r.toFloat(), (260.0 * r.toDouble().pow(-0.178)).toFloat()) }
    return ExercisePredictionCurveUi(
      chartData = PredictionCurveChartData(
        xMin = 1f, xMax = 30f, xUnitLabel = "reps", yUnitLabel = "lb", xTicks = repTicks,
        updatedCurve = updated, priorCurve = prior,
        scatterPoints = listOf(
          CurveScatterPoint(10f, 165f, CurveScatterStyle.PRIOR_HISTORY),
          CurveScatterPoint(8f, 175f, CurveScatterStyle.PRIOR_HISTORY),
          CurveScatterPoint(8f, 185f, CurveScatterStyle.TODAY_HIGHLIGHT),
          CurveScatterPoint(10f, 175f, CurveScatterStyle.TODAY_HIGHLIGHT),
        ),
      ),
      hasPriorBaseline = true,
      isPowerLaw = true,
    )
  }

  private fun sampleSessionOneBwCurve(): ExercisePredictionCurveUi = ExercisePredictionCurveUi(
    chartData = PredictionCurveChartData(
      xMin = 1f, xMax = 30f, xUnitLabel = "reps", yUnitLabel = "eff lb", xTicks = repTicks,
      updatedCurve = (1..30).map { r -> CurvePlotPoint(r.toFloat(), (310.0 * r.toDouble().pow(-0.180)).toFloat()) },
      scatterPoints = listOf(
        CurveScatterPoint(8f, 215f, CurveScatterStyle.TODAY_HIGHLIGHT),
        CurveScatterPoint(10f, 205f, CurveScatterStyle.TODAY_HIGHLIGHT),
      ),
    ),
    hasPriorBaseline = false,
    isPowerLaw = true,
    baselineNote = "Baseline established",
  )

  private fun sampleCalibrationItems(): List<CalibrationExerciseDiffUi> = listOf(
    CalibrationExerciseDiffUi(
      "ex_bench", "Barbell Bench Press", "", "0.185", "0.178", "±5% (Steady)",
      listOf(MuscleScaleDelta(MajorMuscleGroup.CHEST, 1.010, 1.042, 112.0, 116.5)),
      0.185, 0.178, "-3.8%", "252 lb", "260 lb", "+3.2%", "1.010", "1.042", "Chest", true,
    ),
    CalibrationExerciseDiffUi(
      "ex_dip", "Weighted Dip", "", "Initial", "0.180", "±15% (Early)",
      listOf(MuscleScaleDelta(MajorMuscleGroup.CHEST, null, 1.000, null, 140.6)),
      null, 0.180, "New", "Initial", "310 eff lb", "New", showSemRow = false,
    ),
  )

  private fun sampleMuscleLoads(capacityHigh: Boolean): List<MuscleLoadPercentUi> = listOf(
    MuscleLoadPercentUi(MajorMuscleGroup.CHEST, "2,010", "1,750", if (capacityHigh) "115%" else "104%", capacityHigh, if (capacityHigh) 115f else 104f, 88f, 44f),
    MuscleLoadPercentUi(MajorMuscleGroup.BACK, "1,640", "1,600", "103%", false, 103f, 84f, 52f),
  )

  private fun sampleStaminaItems(capacityHigh: Boolean): List<MuscleStaminaUsageUi> = listOf(
    MuscleStaminaUsageUi(
      MajorMuscleGroup.CHEST, 88, if (capacityHigh) 44 else 54, if (capacityHigh) 44 else 34, capacityHigh,
      listOf(SubRegionStaminaUi(MuscleSubRegion.MID_CHEST, "Mid Chest", 90, 48, 42)),
    ),
  )

  private fun sampleLootSummary(total: Int, includeLevelUp: Boolean): LootChestSummary = LootChestSummary(
    totalXpDelta = total,
    bucketA = listOf(LootLineItem("Chest Base Stimulus", 82, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.BASE_STIMULUS, "4 working sets · Barbell Bench Press")),
    bucketB = listOf(LootLineItem("Template Complete", 50, XpBucket.B, null, LootItemCategory.TEMPLATE_COMPLETION, "Upper A completed")),
    levelUps = if (includeLevelUp) listOf(LevelUpEvent(LevelTrack.SEASONAL_ATHLETE, null, 12, 13)) else emptyList(),
    unlockedAchievements = if (includeLevelUp) listOf(AchievementId.FIRST_PR) else emptyList(),
    seasonAthleteProgress = TrackXpProgress(12, if (includeLevelUp) 13 else 12, if (includeLevelUp) 440 else 240, 500, if (includeLevelUp) 88 else 455, if (includeLevelUp) 550 else 500),
    lifetimeAthleteProgress = TrackXpProgress(28, 28, 1220, 2000, 1220 + total, 2000),
  )
}
