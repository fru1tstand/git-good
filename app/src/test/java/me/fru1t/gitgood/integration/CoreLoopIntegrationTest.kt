package me.fru1t.gitgood.integration

import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.io.File
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.fru1t.gitgood.core.contracts.branches.ManageBranchCycleUseCase
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.branches.TemplateItemDraft
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.debrief.DebriefInputPatch
import me.fru1t.gitgood.core.contracts.debrief.FinalizeSegmentUseCase
import me.fru1t.gitgood.core.contracts.debrief.MarkLootboxOpenedUseCase
import me.fru1t.gitgood.core.contracts.debrief.ObserveDebriefUseCase
import me.fru1t.gitgood.core.contracts.debrief.SaveDebriefInputUseCase
import me.fru1t.gitgood.core.contracts.datalab.RunLazyCatchUpUseCase
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.FinishWorkoutUseCase
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveActiveDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveTodayHubUseCase
import me.fru1t.gitgood.core.contracts.workout.StartDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.seedloader.CatalogSeedLoader
import me.fru1t.gitgood.core.model.DerivedDraftState
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Real-stack Core Loop Integration Milestone (`P3-M1`):
 * Executes **Start Template/Blank → Complete Sets → Finish (`PENDING_DEBRIEF`, `0 XP`) →
 * Simulated Relaunch (`RunLazyCatchUpUseCase`) → `Pending Lootbox` → Reveal (`lootboxOpened = true`)
 * → Same-Day 2nd Segment Append** against real Hilt bindings (`CoreLoopBindingsModule` +
 * `PrefsModule` + `TimerModule` + in-memory `GitGoodDatabase` + `:engine:*` + `:core:domain`).
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [35])
class CoreLoopIntegrationTest {

  @get:Rule
  val hiltRule = HiltAndroidRule(this)

  @Inject lateinit var db: GitGoodDatabase
  @Inject lateinit var seedLoader: CatalogSeedLoader
  @Inject lateinit var clock: FakeClockProvider
  @Inject lateinit var exerciseStore: ExerciseStore
  @Inject lateinit var draftStore: DraftStore
  @Inject lateinit var commitStore: CommitStore
  @Inject lateinit var ledgerStore: LedgerStore
  @Inject lateinit var timerController: TimerServiceController
  @Inject lateinit var manageBranchCycle: ManageBranchCycleUseCase
  @Inject lateinit var startDraft: StartDraftUseCase
  @Inject lateinit var observeActiveDraft: ObserveActiveDraftUseCase
  @Inject lateinit var completeSet: CompleteSetUseCase
  @Inject lateinit var mutateDraft: MutateDraftUseCase
  @Inject lateinit var finishWorkout: FinishWorkoutUseCase
  @Inject lateinit var saveDebriefInput: SaveDebriefInputUseCase
  @Inject lateinit var finalizeSegment: FinalizeSegmentUseCase
  @Inject lateinit var observeDebrief: ObserveDebriefUseCase
  @Inject lateinit var markLootboxOpened: MarkLootboxOpenedUseCase
  @Inject lateinit var runLazyCatchUp: RunLazyCatchUpUseCase
  @Inject lateinit var observeTodayHub: ObserveTodayHubUseCase

  @Before
  fun setUp() {
    hiltRule.inject()
  }

  @After
  fun tearDown() {
    timerController.stopAll()
    db.close()
  }

  @Test
  fun coreLoopRealStack_templateToCrashCatchUpLootboxAndSameDaySecondSegmentAppend() = runBlocking {
    val workoutDate = LocalDate.of(2026, 2, 10)
    clock.setDateTime(date = workoutDate, hour = 9, minute = 0, newZoneId = "America/Los_Angeles")
    val currentSeason = SeasonId.fromLocalDate(workoutDate)

    // Seed real curated_exercises.json (235 exercises) into Room
    val catalogAssetFile = File("../core/database/src/main/assets/catalog/curated_exercises.json")
      .takeIf { it.isFile }
      ?: File("core/database/src/main/assets/catalog/curated_exercises.json")
    assertTrue("Curated catalog JSON must exist", catalogAssetFile.isFile)
    seedLoader.seedFromJson(catalogAssetFile.readText())

    val allCatalog = exerciseStore.getAllExercises()
    assertEquals(235, allCatalog.size)
    val benchExercise = allCatalog.first {
      it.activeVersion.majorSubregionRatios.primaryMuscles().contains(MajorMuscleGroup.CHEST) &&
        !it.exercise.isHidden
    }
    val rowExercise = allCatalog.first {
      it.activeVersion.majorSubregionRatios.primaryMuscles().contains(MajorMuscleGroup.BACK) &&
        !it.exercise.isHidden
    }

    val templateId = (manageBranchCycle.saveTemplate(
      TemplateDraft(
        name = "Upper A",
        items = listOf(
          TemplateItemDraft(
            itemType = TemplateItemType.EXACT_EXERCISE,
            exerciseId = benchExercise.exercise.uuid,
            targetSetCount = 2,
            reactiveGoalMin = 6,
            reactiveGoalMax = 10,
            warmupSetCount = 1,
            restSecondsOverride = 120,
          ),
          TemplateItemDraft(
            itemType = TemplateItemType.MUSCLE_SLOT,
            slotMajorMuscleId = MajorMuscleGroup.BACK,
            targetSetCount = 2,
            reactiveGoalMin = 8,
            reactiveGoalMax = 12,
          ),
        ),
      ),
    ) as AppResult.Ok).value

    // === 1. Start Template Draft ===
    assertTrue(startDraft.start(LaunchSource.FromTemplate(templateId = templateId), effortSlider = 6) is AppResult.Ok)
    val activeDraft1 = observeActiveDraft.observe().first()!!
    assertEquals(2, activeDraft1.sections.size)
    assertEquals(DerivedDraftState.DRAFT, observeTodayHub.observe().first().draftSummary?.derivedState)

    // === 2. Complete Warmup (no rest timer) + Working Sets (starts real TimerServiceController) ===
    val benchSets = activeDraft1.sections[0].exercises[0].sets
    val warmupSet = benchSets.first { it.attributes.warmup }
    val workingSets = benchSets.filter { !it.attributes.warmup }
    val slotWorkingSets = activeDraft1.sections[1].exercises[0].sets.filter { !it.attributes.warmup }

    val warmupReceipt = (completeSet.completeWithCustom(warmupSet.setId, 95.0, 8, null, null) as AppResult.Ok).value
    assertNull("Warmup set MUST NOT start Rest Timer", warmupReceipt.restSecondsToStart)
    assertNull(timerController.timerState.value.restRemainingMs)

    clock.advanceMillis(60_000L)
    val workReceipt1 = (completeSet.completeWithCustom(workingSets[0].setId, 185.0, 8, null, null) as AppResult.Ok).value
    assertEquals(120, workReceipt1.restSecondsToStart)
    assertNotNull("Working set MUST start Rest Timer", timerController.timerState.value.restRemainingMs)

    clock.advanceMillis(120_000L)
    completeSet.completeWithCustom(workingSets[1].setId, 185.0, 8, null, null)
    clock.advanceMillis(120_000L)
    completeSet.completeWithCustom(slotWorkingSets[0].setId, 135.0, 10, null, null)
    clock.advanceMillis(120_000L)
    completeSet.completeWithCustom(slotWorkingSets[1].setId, 135.0, 10, null, null)

    // === 3. Finish Workout -> PENDING_DEBRIEF, 0 XP, Draft & Timer Stopped ===
    val finish1 = (finishWorkout.finish() as AppResult.Ok).value
    assertNull(draftStore.getActiveDraft())
    assertNull(timerController.timerState.value.restRemainingMs)

    val rawCommit = commitStore.observeCommitDetail(finish1.commitId).first()!!
    assertEquals(1, rawCommit.segments.size)
    assertEquals(FinalizationStatus.PENDING_DEBRIEF, rawCommit.segments[0].segment.finalizationStatus)
    assertFalse(rawCommit.segments[0].segment.lootboxOpened)
    assertEquals(0, ledgerStore.getTotalsByMuscleAndSeason(currentSeason).athleteLifetimeXp)

    val benchCommitExId = rawCommit.segments[0].sections[0].exercises[0].exercise.id
    assertTrue(
      saveDebriefInput.save(
        finish1.segmentId,
        DebriefInputPatch(
          exerciseRirUpdates = mapOf(benchCommitExId to RirFeedback.MODERATE),
          overallSentiment = WorkoutSentiment.GOOD,
          debriefNote = "Solid morning upper session",
        ),
      ) is AppResult.Ok,
    )

    // === 4. Simulated Relaunch -> RunLazyCatchUpUseCase ===
    clock.advanceMillis(300_000L)
    val catchUpRes = (runLazyCatchUp.runIfNeeded() as AppResult.Ok).value
    assertEquals(1, catchUpRes.finalizedPendingSegments)

    val finalizedCommit1 = commitStore.observeCommitDetail(finish1.commitId).first()!!
    assertEquals(FinalizationStatus.FINALIZED, finalizedCommit1.segments[0].segment.finalizationStatus)
    assertFalse(finalizedCommit1.segments[0].segment.lootboxOpened)

    val xpAfterSeg1 = ledgerStore.getTotalsByMuscleAndSeason(currentSeason).athleteLifetimeXp
    assertTrue("Finalization must award positive XP (was $xpAfterSeg1)", xpAfterSeg1 > 0)
    assertEquals(finish1.segmentId, observeTodayHub.observe().first().pendingLootboxes.single().segmentId)

    // === 5. Pending Lootbox Reveal (`lootboxOpened = true`) ===
    val debriefSnap1 = observeDebrief.observe(finish1.commitId, finish1.segmentId).first()!!
    assertEquals(FinalizationStatus.FINALIZED, debriefSnap1.finalizationStatus)
    assertNotNull(debriefSnap1.lootChestItems)
    assertTrue(markLootboxOpened.markOpened(finish1.segmentId) is AppResult.Ok)
    assertTrue(observeTodayHub.observe().first().pendingLootboxes.isEmpty())

    // === 6. Same-Day Same-Timezone 2nd Workout -> Appends Segment 2 & Awards Delta-XP ===
    clock.advanceMillis(3_600_000L)
    assertTrue(startDraft.start(LaunchSource.BlankSlate, effortSlider = 5) is AppResult.Ok)
    assertTrue(mutateDraft.addExerciseSection(rowExercise.exercise.uuid) is AppResult.Ok)
    val draftEx2Id = observeActiveDraft.observe().first()!!.sections[0].exercises[0].draftExerciseId
    val addedSetIds = (mutateDraft.addPlannedSets(
      draftEx2Id,
      AddSetsRequest.Manual(anchor = 140.0, reactive = 10, attributes = SetAttributes()),
    ) as AppResult.Ok).value
    clock.advanceMillis(90_000L)
    assertTrue(completeSet.completeWithCustom(addedSetIds.single(), 140.0, 10, null, null) is AppResult.Ok)

    val finish2 = (finishWorkout.finish() as AppResult.Ok).value
    assertEquals(finish1.commitId, finish2.commitId)
    assertTrue(finalizeSegment.finalize(finish2.segmentId) is AppResult.Ok)
    assertTrue(markLootboxOpened.markOpened(finish2.segmentId) is AppResult.Ok)

    val combinedCommit = commitStore.observeCommitDetail(finish1.commitId).first()!!
    assertEquals(2, combinedCommit.segments.size)
    assertEquals(0, combinedCommit.segments[0].segment.segmentIndex)
    assertEquals(1, combinedCommit.segments[1].segment.segmentIndex)
    val xpAfterSeg2 = ledgerStore.getTotalsByMuscleAndSeason(currentSeason).athleteLifetimeXp
    assertTrue("Appended Segment 2 must award positive delta-XP ($xpAfterSeg2 > $xpAfterSeg1)", xpAfterSeg2 > xpAfterSeg1)
  }
}
