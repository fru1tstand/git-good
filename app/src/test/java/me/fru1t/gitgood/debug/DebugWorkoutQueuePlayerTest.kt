package me.fru1t.gitgood.debug

import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.io.File
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.debrief.FinalizeSegmentUseCase
import me.fru1t.gitgood.core.contracts.debrief.MarkLootboxOpenedUseCase
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.FinishWorkoutUseCase
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveActiveDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.StartDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.seedloader.CatalogSeedLoader
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
class DebugWorkoutQueuePlayerTest {

  @get:Rule
  val hiltRule = HiltAndroidRule(this)

  @Inject lateinit var database: GitGoodDatabase
  @Inject lateinit var seedLoader: CatalogSeedLoader
  @Inject lateinit var exerciseStore: ExerciseStore
  @Inject lateinit var commitStore: CommitStore
  @Inject lateinit var startDraft: StartDraftUseCase
  @Inject lateinit var observeActiveDraft: ObserveActiveDraftUseCase
  @Inject lateinit var mutateDraft: MutateDraftUseCase
  @Inject lateinit var completeSet: CompleteSetUseCase
  @Inject lateinit var finishWorkout: FinishWorkoutUseCase
  @Inject lateinit var draftStore: DraftStore
  @Inject lateinit var finalizeSegment: FinalizeSegmentUseCase
  @Inject lateinit var markLootboxOpened: MarkLootboxOpenedUseCase
  @Inject lateinit var timerController: TimerServiceController
  @Inject lateinit var fakeClock: FakeClockProvider

  private lateinit var player: DebugWorkoutQueuePlayer

  @Before
  fun setUp() {
    hiltRule.inject()
    fakeClock.setDateTime(LocalDate.of(2026, 4, 20), hour = 10, minute = 0, newZoneId = "UTC")
    val catalogAsset = File("../core/database/src/main/assets/catalog/default_catalog.json")
      .takeIf { it.isFile }
      ?: File("core/database/src/main/assets/catalog/default_catalog.json")
    runBlocking { seedLoader.seedFromJson(catalogAsset.readText(Charsets.UTF_8)) }

    player = DebugWorkoutQueuePlayer(
      exerciseStore = exerciseStore,
      startDraft = startDraft,
      observeActiveDraft = observeActiveDraft,
      mutateDraft = mutateDraft,
      completeSet = completeSet,
      finishWorkout = finishWorkout,
      draftStore = draftStore,
      finalizeSegment = finalizeSegment,
      markLootboxOpened = markLootboxOpened,
    )
  }

  @After
  fun tearDown() {
    timerController.stopAll()
    database.close()
  }

  @Test
  fun parseAndPlay_toolsSimSchema_doesNotDuplicateSetsAndDrivesLiveDraft() = runBlocking {
    val firstEx = exerciseStore.getAllExercises().first { !it.exercise.isHidden }
    val secondEx = exerciseStore.getAllExercises().first {
      !it.exercise.isHidden && it.exercise.uuid != firstEx.exercise.uuid
    }

    val payloadJson = """
      {
        "schemaVersion": 1, "date": "2026-04-20", "sourceFormat": "FITNOTES_SQLITE",
        "workoutNote": "Synthetic session", "extraFutureField": "ignored",
        "exercises": [
          {"order":0,"exerciseId":"${firstEx.exercise.uuid}","exerciseName":"${firstEx.exercise.canonicalName}","restSeconds":90,"sets":[
            {"setIndex":0,"exerciseId":"${firstEx.exercise.uuid}","weightKg":60.0,"reps":8,"isFailure":false},
            {"setIndex":1,"exerciseId":"${firstEx.exercise.uuid}","weightKg":65.0,"reps":6,"isFailure":true}
          ]},
          {"order":1,"exerciseId":"${secondEx.exercise.uuid}","exerciseName":"${secondEx.exercise.canonicalName}","restSeconds":120,"sets":[
            {"setIndex":2,"exerciseId":"${secondEx.exercise.uuid}","weightKg":40.0,"reps":10,"isFailure":false}
          ]}
        ],
        "sets": [
          {"setIndex":0,"exerciseId":"${firstEx.exercise.uuid}","exerciseName":"${firstEx.exercise.canonicalName}","exerciseOrder":0,"setInExercise":0,"weightKg":60.0,"reps":8,"isFailure":false,"note":"warm working"},
          {"setIndex":1,"exerciseId":"${firstEx.exercise.uuid}","exerciseName":"${firstEx.exercise.canonicalName}","exerciseOrder":0,"setInExercise":1,"weightKg":65.0,"reps":6,"isFailure":true},
          {"setIndex":2,"exerciseId":"${secondEx.exercise.uuid}","exerciseName":"${secondEx.exercise.canonicalName}","exerciseOrder":1,"setInExercise":0,"weightKg":40.0,"reps":10,"isFailure":false}
        ]
      }
    """.trimIndent()

    val loaded = (player.loadFromJson(payloadJson) as AppResult.Ok).value
    assertEquals(3, loaded.totalCount)
    assertEquals(3, loaded.remainingCount)
    assertEquals(LocalDate.of(2026, 4, 20), loaded.date)

    val step1 = (player.simulateNextSet() as AppResult.Ok).value
    assertEquals(false, step1.queueFinished)
    assertEquals(1, observeActiveDraft.observe().first()?.completedSetRowsCount)
    assertEquals(2, player.state.value.remainingCount)

    val pendingRef = (player.simulateNextWorkout() as AppResult.Ok).value
    assertEquals(0, player.state.value.remainingCount)
    assertEquals(3, player.state.value.completedCount)
    val commitDetail = commitStore.observeCommitDetail(pendingRef.commitId).first()
    assertNotNull(commitDetail)
    assertEquals(
      FinalizationStatus.PENDING_DEBRIEF,
      commitDetail?.segments?.single()?.segment?.finalizationStatus,
    )
    assertTrue(
      commitDetail?.segments?.single()?.sections
        ?.flatMap { it.exercises }
        ?.flatMap { it.sets }
        ?.size == 3,
    )
  }

  @Test
  fun parse_exercisesOnlyPayload_flattensNestedSets() {
    val json = """
      {
        "date": "2026-04-21",
        "exercises": [
          {
            "exerciseName": "Synthetic Press",
            "sets": [
              { "weightKg": 50.0, "reps": 10 },
              { "anchor": 55.0, "reactive": 8, "isFailure": true }
            ]
          }
        ]
      }
    """.trimIndent()

    val queue = DebugWorkoutQueueParser.parse(json)
    assertEquals(2, queue.sets.size)
    assertEquals("Synthetic Press", queue.sets[0].exerciseName)
    assertEquals(55.0, queue.sets[1].weightKg)
    assertEquals(8, queue.sets[1].reps)
    assertTrue(queue.sets[1].attributes.failure)
  }

  @Test
  fun stageAllAndFinishAll_supportsCardioPinnedDistanceAndFinalizesCleanly() = runBlocking {
    val bench = exerciseStore.getAllExercises().first { !it.exercise.isHidden }
    val running = exerciseStore.getAllExercises().first {
      it.exercise.canonicalName == "Outdoor Run"
    }
    val distanceRun = exerciseStore.getAllExercises().first {
      it.exercise.canonicalName == "Outdoor Run (Distance)"
    }
    // Create an existing open draft first to verify stageAll discards it cleanly.
    startDraft.start(LaunchSource.BlankSlate, effortSlider = 5)

    val json = """
      {"schemaVersion":1,"date":"2026-04-20","sets":[
        {"setIndex":0,"exerciseId":"${bench.exercise.uuid}","exerciseName":"${bench.exercise.canonicalName}","weightKg":80.0,"reps":8,"note":"Strong opener"},
        {"setIndex":1,"exerciseId":"${running.exercise.uuid}","exerciseName":"${running.exercise.canonicalName}","distanceMeters":5000.0,"durationSeconds":1500},
        {"setIndex":2,"exerciseId":"${distanceRun.exercise.uuid}","exerciseName":"${distanceRun.exercise.canonicalName}","distanceMeters":3000.0,"durationSeconds":900}
      ]}
    """.trimIndent()

    player.loadFromJson(json)
    val staged = (player.stageAll() as AppResult.Ok).value
    assertEquals(3, staged.exerciseCount)
    assertEquals(3, staged.setCount)

    val activeDraft = observeActiveDraft.observe().first()!!
    assertEquals(DraftState.DRAFT, activeDraft.state)
    assertEquals(3, activeDraft.totalSetRowsCount)
    val runSet = activeDraft.sections
      .flatMap { it.exercises }
      .first { it.exerciseId == running.exercise.uuid }
      .sets
      .single()
    assertEquals(5000.0, runSet.pinnedValues[MetricDimension.DISTANCE]!!, 0.01)
    assertEquals(5000.0 / 1500.0, runSet.plannedAnchor!!, 0.001)
    assertEquals(1500, runSet.plannedReactive)

    val distRunSet = activeDraft.sections
      .flatMap { it.exercises }
      .first { it.exerciseId == distanceRun.exercise.uuid }
      .sets
      .single()
    assertEquals(900.0, distRunSet.pinnedValues[MetricDimension.DURATION]!!, 0.01)
    assertEquals(3000.0 / 900.0, distRunSet.plannedAnchor!!, 0.001)
    assertEquals(3000, distRunSet.plannedReactive)

    // Reload and run finishAll(finalize = true)
    player.loadFromJson(json)
    val finished = (player.finishAll(finalize = true) as AppResult.Ok).value
    assertTrue(finished.finalized)
    assertEquals(3, finished.setCount)

    val commit = commitStore.observeCommitDetail(finished.ref.commitId).first()!!
    val segment = commit.segments.single().segment
    assertEquals(FinalizationStatus.FINALIZED, segment.finalizationStatus)
    assertTrue(segment.lootboxOpened)
  }

  @Test
  fun stageAll_dropsUnmatchedExercisesWithoutCreatingCatalogEntries_andStagesMatchedSets() = runBlocking {
    val allBefore = exerciseStore.getAllExercises()
    val first = allBefore.first { !it.exercise.isHidden }
    val second = allBefore.first { !it.exercise.isHidden && it.exercise.uuid != first.exercise.uuid }
    val json = """{"schemaVersion":1,"date":"2026-04-20","sets":[
      {"exerciseId":"${first.exercise.uuid}","exerciseName":"${first.exercise.canonicalName}","weightKg":60.0,"reps":8},
      {"exerciseId":"sim_custom_1","exerciseName":"Custom Unmatched A","weightKg":30.0,"reps":10},
      {"exerciseId":"${second.exercise.uuid}","exerciseName":"${second.exercise.canonicalName}","weightKg":40.0,"reps":12},
      {"exerciseId":"sim_custom_2","exerciseName":"Custom Unmatched B","weightKg":25.0,"reps":15}
    ]}"""

    player.loadFromJson(json)
    val staged = (player.stageAll() as AppResult.Ok).value
    assertEquals(2, staged.exerciseCount)
    assertEquals(2, staged.setCount)
    assertEquals(listOf("Custom Unmatched A", "Custom Unmatched B"), staged.droppedExercises)
    assertEquals(2, staged.droppedSetCount)
    assertEquals(allBefore.size, exerciseStore.getAllExercises().size)
    assertEquals(2, observeActiveDraft.observe().first()!!.sections.size)
  }

  @Test
  fun stageAll_allExercisesUnmatched_returnsErrorAndPreservesExistingActiveDraft() = runBlocking {
    val known = exerciseStore.getAllExercises().first { !it.exercise.isHidden }
    val draftId = (startDraft.start(LaunchSource.BlankSlate, effortSlider = 5) as AppResult.Ok).value
    mutateDraft.addExerciseSection(known.exercise.uuid)
    val json = """{"schemaVersion":1,"date":"2026-04-20","sets":[
      {"exerciseId":"sim_custom_only","exerciseName":"Mystery Machine","weightKg":50.0,"reps":10}
    ]}"""

    player.loadFromJson(json)
    val err = player.stageAll() as AppResult.Err
    assertTrue((err.error as AppError.ValidationError).reason.contains("Mystery Machine"))
    assertEquals(listOf("Mystery Machine"), player.lastDropReport.exercises)
    assertEquals(1, player.lastDropReport.setCount)
    val active = observeActiveDraft.observe().first()
    assertEquals(draftId, active?.draftId)
    assertEquals(1, active?.sections?.size)
  }

  @Test
  fun finishAll_dropsUnmatchedExercisesAndFinalizesMatchedSets() = runBlocking {
    val known = exerciseStore.getAllExercises().first { !it.exercise.isHidden }
    val json = """{"schemaVersion":1,"date":"2026-04-20","sets":[
      {"exerciseId":"${known.exercise.uuid}","exerciseName":"${known.exercise.canonicalName}","weightKg":70.0,"reps":6},
      {"exerciseId":"sim_custom_drop","exerciseName":"Unmatched Cable","weightKg":20.0,"reps":12}
    ]}"""

    player.loadFromJson(json)
    val finished = (player.finishAll(finalize = true) as AppResult.Ok).value
    assertEquals(1, finished.exerciseCount)
    assertEquals(1, finished.setCount)
    assertEquals(listOf("Unmatched Cable"), finished.droppedExercises)
    assertEquals(1, finished.droppedSetCount)
    val segment = commitStore.observeCommitDetail(finished.ref.commitId).first()!!.segments.single().segment
    assertEquals(FinalizationStatus.FINALIZED, segment.finalizationStatus)
  }
}
