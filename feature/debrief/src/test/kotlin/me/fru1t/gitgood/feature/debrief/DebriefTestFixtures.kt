package me.fru1t.gitgood.feature.debrief

import androidx.lifecycle.SavedStateHandle
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.debrief.DebriefSnapshot
import me.fru1t.gitgood.core.contracts.debrief.FinalizeSegmentUseCase
import me.fru1t.gitgood.core.contracts.debrief.LevelUpEvent
import me.fru1t.gitgood.core.contracts.debrief.LootChestSummary
import me.fru1t.gitgood.core.contracts.debrief.LootItemCategory
import me.fru1t.gitgood.core.contracts.debrief.LootLineItem
import me.fru1t.gitgood.core.contracts.debrief.MuscleStaminaUsageItem
import me.fru1t.gitgood.core.contracts.debrief.ObserveDebriefUseCase
import me.fru1t.gitgood.core.contracts.debrief.SubRegionShiftItem
import me.fru1t.gitgood.core.contracts.debrief.SubRegionShiftSummary
import me.fru1t.gitgood.core.contracts.debrief.SubRegionStaminaItem
import me.fru1t.gitgood.core.contracts.debrief.TemplateCompletionResult
import me.fru1t.gitgood.core.contracts.debrief.TrackXpProgress
import me.fru1t.gitgood.core.contracts.debrief.UnansweredRirItem
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.model.ExerciseCalibrationDelta
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.FrozenCalibrationDiff
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleScaleDelta
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.store.FakeCalibrationStore
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeFinalizeSegmentUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeMarkLootboxOpenedUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeSaveDebriefInputUseCase
import me.fru1t.gitgood.feature.debrief.contract.CalibrationExerciseDiffUi
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.ExerciseDiffUi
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
import me.fru1t.gitgood.feature.debrief.viewmodel.DebriefViewModel

internal object DebriefTestFixtures {

  fun pendingSnapshot(
    commitId: String = "commit_1",
    segmentId: String = "seg_1",
    canUpdateTemplate: Boolean = true,
  ): DebriefSnapshot = DebriefSnapshot(
    commitId = commitId,
    segmentId = segmentId,
    segmentIndex = 0,
    totalSegmentsInCommit = 1,
    availableSegmentIds = listOf(segmentId),
    localDate = LocalDate.of(2026, 2, 10),
    originType = if (canUpdateTemplate) OriginType.TEMPLATE else OriginType.BLANK,
    finalizationStatus = FinalizationStatus.PENDING_DEBRIEF,
    lootboxOpened = false,
    unansweredRirExercises = listOf(
      UnansweredRirItem(
        commitExerciseId = "ce_1",
        exerciseId = "ex_press_1",
        canonicalName = "Synthetic Barbell Bench Press",
        workingSetsCount = 3,
      ),
    ),
    canUpdateTemplate = canUpdateTemplate,
    workoutTemplateId = if (canUpdateTemplate) "tpl_upper_1" else null,
    workoutTemplateName = if (canUpdateTemplate) "Synthetic Upper A" else null,
    elapsedDurationMs = 1_800_000L,
    workingSetsCount = 3,
    totalCompletedReps = 24,
  )

  fun finalizedSnapshot(
    commitId: String = "commit_1",
    segmentId: String = "seg_1",
    lootboxOpened: Boolean = false,
    isSoleZeroRep: Boolean = false,
    totalSegments: Int = 1,
    availableSegmentIds: List<String> = listOf(segmentId),
  ): DebriefSnapshot = DebriefSnapshot(
    commitId = commitId,
    segmentId = segmentId,
    segmentIndex = availableSegmentIds.indexOf(segmentId).coerceAtLeast(0),
    totalSegmentsInCommit = totalSegments,
    availableSegmentIds = availableSegmentIds,
    localDate = LocalDate.of(2026, 2, 10),
    originType = OriginType.TEMPLATE,
    finalizationStatus = FinalizationStatus.FINALIZED,
    lootboxOpened = lootboxOpened,
    elapsedDurationMs = 1_800_000L,
    workingSetsCount = if (isSoleZeroRep) 1 else 3,
    totalCompletedReps = if (isSoleZeroRep) 0 else 24,
    isSoleZeroRepCommit = isSoleZeroRep,
    seasonId = SeasonId("2026-Q1"),
    muscleStaminaUsage = if (isSoleZeroRep) emptyList() else listOf(
      MuscleStaminaUsageItem(MajorMuscleGroup.CHEST, 88f, 43f, 1.40, 1.20, true, listOf(SubRegionStaminaItem(MuscleSubRegion.MID_CHEST, 90f, 45f, 1.0))),
    ),
    lootChestItems = LootChestSummary(
      totalXpDelta = if (isSoleZeroRep) 0 else 120,
      bucketA = if (isSoleZeroRep) emptyList() else listOf(
        LootLineItem("Chest Base Stimulus", 90, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.BASE_STIMULUS, "3 working sets · Synthetic Barbell Bench Press"),
      ),
      bucketB = if (isSoleZeroRep) emptyList() else listOf(
        LootLineItem("Streak Bonus", 30, XpBucket.B, category = LootItemCategory.STREAK, subtitle = "Daily training cadence"),
      ),
      seasonAthleteProgress = if (isSoleZeroRep) null else TrackXpProgress(12, 12, 240, 500, 360, 500),
      lifetimeAthleteProgress = if (isSoleZeroRep) null else TrackXpProgress(28, 28, 1200, 2000, 1320, 2000),
    ),
    calibrationDiff = FrozenCalibrationDiff(
      exerciseDeltas = listOf(
        ExerciseCalibrationDelta(
          exerciseId = "ex_press_1",
          previousKe = 0.040,
          newKe = 0.044,
          muscleScaleDeltas = listOf(
            MuscleScaleDelta(MajorMuscleGroup.CHEST, previousSem = 1.00, newSem = 1.05),
          ),
        ),
      ),
    ),
  )

  fun createViewModel(
    observeUseCase: ObserveDebriefUseCase,
    saveUseCase: FakeSaveDebriefInputUseCase = FakeSaveDebriefInputUseCase(),
    finalizeUseCase: FinalizeSegmentUseCase = FakeFinalizeSegmentUseCase(),
    markLootboxUseCase: FakeMarkLootboxOpenedUseCase = FakeMarkLootboxOpenedUseCase(),
    calibrationStore: FakeCalibrationStore = FakeCalibrationStore(),
    exerciseStore: FakeExerciseStore = FakeExerciseStore(),
    commitId: String = "commit_1",
    segmentId: String = "seg_1",
    mode: DebriefLaunchMode = DebriefLaunchMode.LIVE,
    dispatchers: FakeDispatcherProvider,
  ): DebriefViewModel = DebriefViewModel(
    observeDebriefUseCase = observeUseCase,
    saveDebriefInputUseCase = saveUseCase,
    finalizeSegmentUseCase = finalizeUseCase,
    markLootboxOpenedUseCase = markLootboxUseCase,
    preferencesStore = FakePreferencesStore(),
    exerciseStore = exerciseStore,
    calibrationStore = calibrationStore,
    savedStateHandle = SavedStateHandle(mapOf("commitId" to commitId, "segmentId" to segmentId, "mode" to mode.name)),
    dispatchers = dispatchers,
  )

  fun uiPendingContent(
    canUpdateTemplate: Boolean,
    totalSegments: Int = 1,
    isRoughOrLight: Boolean = false,
  ): DebriefContent = DebriefContent(
    commitId = "commit_1",
    segmentId = "seg_1",
    segmentDisplayNumber = 1,
    totalSegmentsInCommit = totalSegments,
    availableSegmentIds = if (totalSegments > 1) listOf("seg_1", "seg_2") else listOf("seg_1"),
    localDateLabel = "Feb 10, 2026",
    originType = if (canUpdateTemplate) OriginType.TEMPLATE else OriginType.BLANK,
    launchMode = DebriefLaunchMode.LIVE,
    finalizationStatus = FinalizationStatus.PENDING_DEBRIEF,
    lootboxOpened = false,
    elapsedDurationLabel = "30:00",
    workingSetsCount = if (isRoughOrLight) 0 else 3,
    totalCompletedReps = if (isRoughOrLight) 0 else 24,
    isSoleZeroRepCommit = isRoughOrLight,
    unansweredRirExercises = listOf(
      UnansweredRirItem("ce_1", "ex_press_1", "Synthetic Barbell Bench Press", workingSetsCount = 3),
    ),
    canUpdateTemplate = canUpdateTemplate,
    workoutTemplateName = if (canUpdateTemplate) "Synthetic Upper A" else null,
    dataLabFact = if (isRoughOrLight) {
      "Rough days happen — showing up and logging keeps your calibration honest."
    } else {
      "Data Lab: ~3.1 grand pianos moved across 3 sets (24 reps)."
    },
    dataLabFacts = if (isRoughOrLight) {
      listOf("Rough days happen — showing up and logging keeps your calibration honest.")
    } else {
      listOf(
        "Data Lab: ~3.1 grand pianos moved across 3 sets (24 reps).",
        "Data Lab: 24 clean reps banked — prediction curve ready for calibration.",
      )
    },
    isRoughOrLightSession = isRoughOrLight,
    templateDiffPreviewLines = if (!canUpdateTemplate) emptyList() else listOf(
      TemplateDiffLineUi(TemplateDiffKind.ADDED, "Sets: Synthetic Barbell Bench Press (3 sets synced)"),
      TemplateDiffLineUi(TemplateDiffKind.MODIFIED, "Progression baseline refreshed from 24 reps"),
      TemplateDiffLineUi(TemplateDiffKind.REMOVED, "Unused or skipped slots pruned on next launch"),
    ),
  )

  fun uiFinalizedContent(
    launchMode: DebriefLaunchMode = DebriefLaunchMode.LIVE,
    lootboxOpened: Boolean = false,
    isSoleZeroRep: Boolean = false,
    totalSegments: Int = 1,
    drawerOpen: Boolean = false,
  ): DebriefContent = DebriefContent(
    commitId = "commit_1",
    segmentId = if (totalSegments > 1) "seg_2" else "seg_1",
    segmentDisplayNumber = if (totalSegments > 1) 2 else 1,
    totalSegmentsInCommit = totalSegments,
    availableSegmentIds = if (totalSegments > 1) listOf("seg_1", "seg_2") else listOf("seg_1"),
    localDateLabel = "Feb 10, 2026",
    originType = OriginType.TEMPLATE,
    launchMode = launchMode,
    finalizationStatus = FinalizationStatus.FINALIZED,
    lootboxOpened = lootboxOpened,
    elapsedDurationLabel = "30:00",
    workingSetsCount = if (isSoleZeroRep) 1 else 3,
    totalCompletedReps = if (isSoleZeroRep) 0 else 24,
    isSoleZeroRepCommit = isSoleZeroRep,
    workoutDiff = WorkoutDiffUi(
      exerciseDiffs = listOf(
        ExerciseDiffUi(
          "ex_press_1", "Synthetic Barbell Bench Press", MajorMuscleGroup.CHEST,
          "2400 lb", "2200 lb", "+9.1%", "185 lb x 8", setOf(PrType.ESTIMATED_MAX),
        ),
      ),
      muscleDiffs = emptyList(),
      totalEffectiveTonnageLabel = if (isSoleZeroRep) "0 lb" else "2400 lb",
      totalWorkingSets = if (isSoleZeroRep) 1 else 3,
    ),
    muscleLoadPercents = listOf(MuscleLoadPercentUi(MajorMuscleGroup.CHEST, "1.40", "1.20", "117%", isCapacityHigh = !isSoleZeroRep)),
    muscleStaminaItems = if (isSoleZeroRep) emptyList() else listOf(
      MuscleStaminaUsageUi(MajorMuscleGroup.CHEST, 88, 43, 45, true, listOf(SubRegionStaminaUi(MuscleSubRegion.MID_CHEST, "Mid Chest", 90, 45, 45))),
    ),
    systemicRatioLabel = if (isSoleZeroRep) "0.00" else "1.17",
    capacityHighMuscles = if (isSoleZeroRep) emptyList() else listOf(MajorMuscleGroup.CHEST),
    templateCompletion = TemplateCompletionResult(
      "tpl_1", "Synthetic Upper A",
      if (isSoleZeroRep) TemplateCompletionStatus.INCOMPLETE else TemplateCompletionStatus.COMPLETE,
      cycleCompletedCount = 2, cycleTotalCount = 4,
    ),
    cycleBadgeLabel = "Cycle 2/4",
    subRegionShift = SubRegionShiftSummary(SubRegionWindow.DAYS_42, 0.14, 0.11, listOf(SubRegionShiftItem(MuscleSubRegion.MID_CHEST, 0.42, 0.45, 0.45))),
    lootChest = LootChestSummary(
      totalXpDelta = if (isSoleZeroRep) 0 else 185,
      bucketA = if (isSoleZeroRep) emptyList() else listOf(
        LootLineItem("Chest Base Stimulus", 140, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.BASE_STIMULUS, "3 working sets · Synthetic Barbell Bench Press"),
      ),
      bucketB = if (isSoleZeroRep) emptyList() else listOf(
        LootLineItem("Streak Consistency", 45, XpBucket.B, category = LootItemCategory.STREAK, subtitle = "Daily training cadence"),
      ),
      deltaNote = if (totalSegments > 1) "Same-day segment #2 delta applied." else null,
      levelUps = if (isSoleZeroRep) emptyList() else listOf(LevelUpEvent(LevelTrack.SEASONAL_MUSCLE, MajorMuscleGroup.CHEST, 2, 3)),
      seasonAthleteProgress = if (isSoleZeroRep) null else TrackXpProgress(12, 12, 200, 500, 385, 500),
      lifetimeAthleteProgress = if (isSoleZeroRep) null else TrackXpProgress(28, 28, 1215, 2000, 1400, 2000),
    ),
    seasonLabel = "Season: S2026Q4",
    seasonTrackProgress = if (isSoleZeroRep) null else TrackXpProgressUi(12, 12, 0.40f, 0.77f, 385, 500, false),
    lifetimeTrackProgress = if (isSoleZeroRep) null else TrackXpProgressUi(28, 28, 0.61f, 0.70f, 1400, 2000, false),
    seasonXpProgressBefore = 0.40f,
    seasonXpProgressAfter = 0.77f,
    lifetimeXpProgressAfter = 0.70f,
    calibrationDiffDrawerOpen = drawerOpen,
    calibrationDiffItems = listOf(
      CalibrationExerciseDiffUi(
        "ex_press_1", "Synthetic Barbell Bench Press", "", "0.040", "0.044", "±15% (Early)",
        listOf(MuscleScaleDelta(MajorMuscleGroup.CHEST, 1.000, 1.050)),
      ),
    ),
    reanchorEvents = listOf(
      ReferenceReanchorEventUi(MajorMuscleGroup.CHEST, "Synthetic Dumbbell Press", "Synthetic Barbell Bench Press"),
    ),
    nonagonBeforeScores = MajorMuscleGroup.entries.associateWith { it.defaultNonagonShare.toFloat() },
    nonagonAfterScores = MajorMuscleGroup.entries.associateWith {
      if (it == MajorMuscleGroup.CHEST && !isSoleZeroRep) (it.defaultNonagonShare.toFloat() * 1.35f)
      else it.defaultNonagonShare.toFloat()
    },
    nonagonTargetShares = MajorMuscleGroup.entries.associateWith { it.defaultNonagonShare.toFloat() },
    trainedMuscleBadges = if (isSoleZeroRep) emptyList() else listOf(
      TrainedMuscleBadgeUi(
        MajorMuscleGroup.CHEST, 3, xpGainLabel = "+140 XP", scoreLabel = "Cap High",
        readinessPct = 43f, progressFraction = 0.85f, isCapacityHigh = true, leveledUp = true,
        seasonalLevelBefore = 2, beforeProgressFraction = 0.55f,
        subAreaShifts = listOf(
          SkillSubAreaShiftUi("Mid Chest", 42, 45, "+3%", true, deltaPct = 3),
          SkillSubAreaShiftUi("Upper Chest", 32, 30, "−2%", false, deltaPct = -2),
          SkillSubAreaShiftUi("Lower Chest", 26, 25, "−1%", false, deltaPct = -1),
        ),
      ),
    ),
  )
}
