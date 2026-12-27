package me.fru1t.gitgood.debug

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.fru1t.gitgood.core.contracts.branches.ManageBranchCycleUseCase
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.debrief.FinalizeSegmentUseCase
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.FinishWorkoutUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveActiveDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.StartDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.seedloader.CatalogSeedLoader
import me.fru1t.gitgood.core.model.DerivedDraftState
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.deriveDraftState
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [35])
class DebugScenarioSeederTest {

  @get:Rule
  val hiltRule = HiltAndroidRule(this)

  @Inject lateinit var database: GitGoodDatabase
  @Inject lateinit var catalogSeedLoader: CatalogSeedLoader
  @Inject lateinit var exerciseStore: ExerciseStore
  @Inject lateinit var draftStore: DraftStore
  @Inject lateinit var commitStore: CommitStore
  @Inject lateinit var manageBranchCycle: ManageBranchCycleUseCase
  @Inject lateinit var startDraft: StartDraftUseCase
  @Inject lateinit var observeActiveDraft: ObserveActiveDraftUseCase
  @Inject lateinit var completeSet: CompleteSetUseCase
  @Inject lateinit var finishWorkout: FinishWorkoutUseCase
  @Inject lateinit var finalizeSegment: FinalizeSegmentUseCase
  @Inject lateinit var timerController: TimerServiceController
  @Inject lateinit var clockProvider: ClockProvider
  @Inject lateinit var fakeClock: FakeClockProvider

  private lateinit var seeder: DebugScenarioSeeder

  @Before
  fun setUp() {
    hiltRule.inject()
    fakeClock.setDateTime(LocalDate.of(2026, 4, 15), hour = 9, minute = 0, newZoneId = "America/Los_Angeles")
    seeder = DebugScenarioSeeder(
      context = ApplicationProvider.getApplicationContext<Context>(),
      database = database,
      catalogSeedLoader = catalogSeedLoader,
      exerciseStore = exerciseStore,
      draftStore = draftStore,
      commitStore = commitStore,
      manageBranchCycle = manageBranchCycle,
      startDraft = startDraft,
      observeActiveDraft = observeActiveDraft,
      completeSet = completeSet,
      finishWorkout = finishWorkout,
      finalizeSegment = finalizeSegment,
      clockProvider = clockProvider,
    )
  }

  @After
  fun tearDown() {
    timerController.stopAll()
    database.close()
  }

  @Test
  fun seed_empty_clearsStateAndKeepsCatalogReadyWithoutStarterPlans() = runBlocking {
    val result = seeder.seed(DebugScenario.EMPTY)

    assertEquals(DebugScenario.EMPTY, result.scenario)
    assertNull(draftStore.getActiveDraft())
    assertTrue(commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1)).isEmpty())
    assertTrue(exerciseStore.getAllExercises().isNotEmpty())
    assertEquals(0, database.planningDao().countTemplates())
    assertEquals(0, database.planningDao().countBranches())
  }

  @Test
  fun seed_midWorkoutPr_createsActiveDraftWithCompletedPrSetAndRemainingPlannedSets() = runBlocking {
    val result = seeder.seed(DebugScenario.MID_WORKOUT_PR)

    assertNotNull(result.activeDraftId)
    val draft = observeActiveDraft.observe().first()
    assertNotNull(draft)
    assertEquals(1, draft!!.completedSetRowsCount)
    assertTrue(draft.totalSetRowsCount > draft.completedSetRowsCount)
    assertTrue(
      "Expected mid_workout_pr seed to flag PR against baseline segment",
      result.prTriggeredOnSeed || draft.sections.flatMap { it.completedSets }.any { it.isPrFlagged },
    )
  }

  @Test
  fun seed_staleDraft_persistsDraftPastStaleThreshold() = runBlocking {
    val result = seeder.seed(DebugScenario.STALE_DRAFT)

    assertNotNull(result.activeDraftId)
    val persisted = draftStore.getActiveDraft()
    assertNotNull(persisted)
    assertEquals(
      DerivedDraftState.STALE,
      deriveDraftState(persisted!!.draft, clockProvider.nowUtcMillis()),
    )
  }

  @Test
  fun seed_pendingDebrief_leavesSegmentPendingDebrief() = runBlocking {
    val result = seeder.seed(DebugScenario.PENDING_DEBRIEF)

    val ref = result.pendingDebrief
    assertNotNull(ref)
    assertNull(draftStore.getActiveDraft())
    val detail = commitStore.observeCommitDetail(ref!!.commitId).first()
    assertEquals(
      FinalizationStatus.PENDING_DEBRIEF,
      detail?.segments?.single()?.segment?.finalizationStatus,
    )
  }
}
