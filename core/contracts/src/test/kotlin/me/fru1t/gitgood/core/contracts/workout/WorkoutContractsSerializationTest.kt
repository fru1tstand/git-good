package me.fru1t.gitgood.core.contracts.workout

import java.time.LocalDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.model.BodyweightEffSource
import me.fru1t.gitgood.core.model.DerivedDraftState
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutContractsSerializationTest {

  private val json = Json

  @Test
  fun launchSourceVariantsRoundTrip() {
    val proposal = WorkoutPlanProposal(
      title = "Upper Neglect Push",
      estimatedDurationMinutes = 45,
      exercises = listOf(
        PlannedExerciseItem(
          exerciseId = "ex-1",
          exerciseVersionId = "ev-1",
          canonicalName = "Overhead Press",
          targetSetCount = 3,
          reactiveGoalMin = 6,
          reactiveGoalMax = 10,
          restSeconds = 120,
          predictedAnchor = 45.0,
          predictedReactive = 8,
          predictionTier = 2,
        ),
      ),
      targetedMuscles = setOf(MajorMuscleGroup.SHOULDERS, MajorMuscleGroup.TRICEPS),
      rationale = "Targets fresh shoulders",
    )

    val sources: List<LaunchSource> = listOf(
      LaunchSource.FromTemplate(templateId = "tpl-1", branchId = "br-1"),
      LaunchSource.BlankSlate,
      LaunchSource.FromPlan(planProposal = proposal, originType = OriginType.LOCAL_PLAN),
      LaunchSource.FromCopyCommit(commitId = "c-9"),
      LaunchSource.FromMuscles(muscleIds = listOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.BACK), targetWorkingSetsPerSlot = 4),
    )

    for (source in sources) {
      val encoded = json.encodeToString<LaunchSource>(source)
      assertEquals(source, json.decodeFromString<LaunchSource>(encoded))
    }
  }

  @Test
  fun addSetsAndStaleResolutionRoundTrip() {
    val requests: List<AddSetsRequest> = listOf(
      AddSetsRequest.QuickAdd(QuickAddPillType.WARMUP_RAMP),
      AddSetsRequest.QuickAdd(QuickAddPillType.WARMUP_SINGLE, pinnedTupleKey = "incline=15"),
      AddSetsRequest.Manual(
        anchor = 60.0,
        reactive = 8,
        count = 2,
        pinnedValues = mapOf(MetricDimension.INCLINE to 15.0),
        attributes = SetAttributes(failure = true),
      ),
      AddSetsRequest.CopyFromHistory(commitSets = emptyList()),
    )
    for (req in requests) {
      val encoded = json.encodeToString<AddSetsRequest>(req)
      assertEquals(req, json.decodeFromString<AddSetsRequest>(encoded))
    }

    val resolution: StaleResolution = StaleResolution.CommittedWithDebrief(
      pendingDebrief = PendingDebriefRef(
        commitId = "c-1",
        segmentId = "s-1",
        localDate = LocalDate.of(2026, 11, 24),
        originType = OriginType.TEMPLATE,
      ),
      copiedDraftId = "d-2",
    )
    val encodedRes = json.encodeToString<StaleResolution>(resolution)
    assertEquals(resolution, json.decodeFromString<StaleResolution>(encodedRes))
  }

  @Test
  fun todayHubAndTimerSnapshotRoundTrip() {
    val snapshot = TodayHubSnapshot(
      draftSummary = DraftSummary(
        draftId = "d-1",
        derivedState = DerivedDraftState.PAUSED,
        templateName = "Push A",
        originLocalDate = LocalDate.of(2026, 11, 29),
        completedSets = 3,
        totalSets = 12,
      ),
      pendingLootboxes = listOf(
        PendingLootboxRef(
          commitId = "c-1",
          segmentId = "seg-1",
          localDate = LocalDate.of(2026, 11, 28),
          originType = OriginType.TEMPLATE,
          xpDeltaTotal = 240,
        ),
      ),
      characterSummary = CharacterHubSummary(
        seasonalLevel = 4,
        seasonalXp = 1200,
        seasonalXpToNext = 800,
        lifetimeLevel = 9,
        effectiveStreakDisplay = 5.0,
        freeRestAllowed = 2,
        freeRestRemaining = 1,
        muscleSummaries = listOf(
          MuscleHubSummary(
            muscleId = MajorMuscleGroup.CHEST,
            capacity42d = 12.4,
            nonagonNormalizedScore = 1.05,
            acute7d = 11.2,
            freshness = 1.2,
            neglectState = NeglectState.NONE,
            isColdStart = false,
          ),
        ),
        cardioStaminaRatio = 0.75,
        playerVisualMode = PlayerVisualMode.FEMALE,
      ),
      bodyweightSummary = BodyweightSummary(
        bwEffKg = 78.5,
        bwEffSource = BodyweightEffSource.TRAILING_7D_AVERAGE,
        trailing7dSampleCount = 4,
        latest = null,
        todayCheckinLogged = true,
        preferredWeightUnit = WeightUnit.LB,
      ),
      unviewedRewindSeasonId = SeasonId.parse("2026-Q3"),
      hasArchivedRewinds = true,
    )

    val encoded = json.encodeToString(snapshot)
    assertEquals(snapshot, json.decodeFromString<TodayHubSnapshot>(encoded))

    val timer = TimerSnapshot(
      elapsedWorkoutMs = 600_000L,
      timerMode = TimerMode.STOPWATCH,
      restRemainingMs = 45_000L,
      restDurationMs = 90_000L,
      stopwatchMs = 12_000L,
      stopwatchRunning = true,
      isPaused = false,
      pendingPauseOnRestZero = true,
    )
    assertEquals(timer, json.decodeFromString<TimerSnapshot>(json.encodeToString(timer)))
    assertEquals(DraftState.ACTIVE, DraftState.ACTIVE)

    val activeState = ActiveDraftState(
      draftId = "d-slot",
      state = DraftState.DRAFT,
      originType = OriginType.BLANK,
      originLocalDate = LocalDate.of(2026, 11, 29),
      effortSlider = 5,
      completedSetRowsCount = 0,
      totalSetRowsCount = 0,
      totalCompletedExercises = 0,
      totalCompletedReps = 0,
      sections = emptyList(),
      setCountMode = DraftSetCountMode.AUTO,
      hasManualPins = true,
      muscleSlots = listOf(
        ActiveDraftMuscleSlotItem(
          slotId = "ms-1",
          majorMuscleId = MajorMuscleGroup.CHEST,
          targetWorkingSets = 3,
          suggestedExerciseId = "ex-1",
          suggestedExerciseName = "Bench Press",
        ),
      ),
    )
    assertEquals(activeState, json.decodeFromString<ActiveDraftState>(json.encodeToString(activeState)))

    val pickerState = TemplatePickerState(
      activeBranchId = "br-1",
      activeBranchName = "Upper/Lower",
      branchTemplates = listOf(
        TemplatePickerItem(
          templateId = "tpl-1",
          name = "Upper A",
          targetedMuscleIds = listOf(MajorMuscleGroup.CHEST),
          exerciseCount = 1,
          hasMuscleSlots = false,
          estimatedDurationMinutes = 30,
          muscleSetCounts = mapOf(MajorMuscleGroup.CHEST to 3),
        ),
      ),
      inactiveBranches = listOf(
        InactiveBranchPickerGroup(
          branchId = "br-2",
          branchName = "PPL",
          templates = emptyList(),
        ),
      ),
    )
    assertEquals(pickerState, json.decodeFromString<TemplatePickerState>(json.encodeToString(pickerState)))
  }
}
