package me.fru1t.gitgood.core.database.store.planning

import java.time.LocalDate
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftSectionAggregate
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.Draft
import me.fru1t.gitgood.core.model.DraftExercise
import me.fru1t.gitgood.core.model.DraftMuscleSlot
import me.fru1t.gitgood.core.model.DraftSection
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DraftStoreImplTest {
  private lateinit var db: GitGoodDatabase
  private lateinit var store: DraftStoreImpl

  @Before
  fun setUp() {
    db = GitGoodDatabaseTestHelper.createInMemoryDb()
    store = DraftStoreImpl(db.draftDao(), FakeDispatcherProvider())
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun multiSectionSupersetDraftRoundTripsAndPreservesOrdering() = runBlocking {
    val supersetStation = StationSnapshot(
      presetId = "preset_1",
      presetName = "Cable Stack",
      pulleyRatio = 0.5,
      implementCount = 1,
      loadMode = LoadMode.COMBINED_BILATERAL,
      baseWeightSi = 0.0,
      incrementStep = 2.5,
      inputUnit = InputUnit.LB,
    )
    val draft = DraftAggregate(
      draft = Draft(
        id = "draft_main",
        state = DraftState.ACTIVE,
        originType = OriginType.TEMPLATE,
        originLocalDate = LocalDate.of(2026, 4, 10),
        workoutTemplateId = "tpl_upper",
        branchId = "br_main",
        copiedFromTemplateName = null,
        effortSlider = 8,
        startedAtUtc = 1_000_000L,
        lastActivityAtUtc = 1_005_000L,
        firstSetTimestampUtc = 1_001_000L,
        elapsedMs = 300_000L,
        setCountMode = DraftSetCountMode.AUTO,
        isEffortLocked = true,
      ),
      muscleSlots = listOf(
        DraftMuscleSlot(id = "ms_2", majorMuscleId = MajorMuscleGroup.BACK, targetWorkingSets = 4, sortOrder = 1),
        DraftMuscleSlot(id = "ms_1", majorMuscleId = MajorMuscleGroup.CHEST, targetWorkingSets = 3, sortOrder = 0),
      ),
      sections = listOf(
        // Intentionally provide section sortOrder 1 before 0 to assert ordering on read
        DraftSectionAggregate(
          section = DraftSection("sec_ss", "draft_main", sortOrder = 1, isSupersetGroup = true),
          exercises = listOf(
            DraftExerciseAggregate(
              exercise = DraftExercise(
                id = "dex_b",
                sectionId = "sec_ss",
                exerciseId = "ex_curl",
                exerciseVersionId = "ex_curl_v1",
                sortOrder = 1,
                stationSnapshot = supersetStation,
                targetZone = CardioZone.ZONE_2,
                rirFeedback = RirFeedback.MODERATE,
                isSetCountManuallyEdited = true,
                setupNotesOverride = "Low bench pin",
              ),
              sets = listOf(
                DraftSet(
                  id = "set_b2",
                  draftExerciseId = "dex_b",
                  sequenceIndex = 1,
                  exerciseVersionId = "ex_curl_v1",
                  pinnedTupleKey = "duration=30",
                  pinnedValues = mapOf(MetricDimension.DURATION to 30.0),
                  plannedAnchor = 15.0,
                  plannedReactive = 12,
                  actualAnchor = 15.0,
                  actualReactive = 10,
                  isCompleted = true,
                  completedAtUtc = 1_004_000L,
                  isUnilateralSplit = true,
                  actualReactiveLeft = 10,
                  actualReactiveRight = 10,
                  stationSnapshot = supersetStation,
                  targetZone = CardioZone.ZONE_3_4,
                  attributes = SetAttributes(dropSet = true),
                  autoFailureTriggered = false,
                  wasSwapped = true,
                  predictionTier = 2,
                  isAnchorPinned = true,
                  isReactivePinned = true,
                  basePlannedAnchor = 12.5,
                  basePlannedReactive = 10,
                  plannedReactiveLeft = 12,
                  plannedReactiveRight = 11,
                  targetReactiveMin = 8,
                  targetReactiveMax = 12,
                ),
                DraftSet(
                  id = "set_b1",
                  draftExerciseId = "dex_b",
                  sequenceIndex = 0,
                  exerciseVersionId = "ex_curl_v1",
                  stationSnapshot = supersetStation,
                  attributes = SetAttributes(warmup = true),
                ),
              ),
            ),
            DraftExerciseAggregate(
              exercise = DraftExercise(
                id = "dex_a",
                sectionId = "sec_ss",
                exerciseId = "ex_tri",
                exerciseVersionId = "ex_tri_v1",
                sortOrder = 0,
                customSectionTitle = "Arms Superset",
                restSecondsOverride = 90,
                stationSnapshot = supersetStation,
                isCutShort = true,
                autoFilledFromMuscleSlotId = "slot_1",
              ),
              sets = emptyList(),
            ),
          ),
        ),
        DraftSectionAggregate(
          section = DraftSection("sec_single", "draft_main", sortOrder = 0, isSupersetGroup = false),
          exercises = listOf(
            DraftExerciseAggregate(
              exercise = DraftExercise(
                id = "dex_main",
                sectionId = "sec_single",
                exerciseId = "ex_bench",
                exerciseVersionId = "ex_bench_v1",
                sortOrder = 0,
                stationSnapshot = StationSnapshot(),
              ),
              sets = listOf(
                DraftSet(
                  id = "set_m1",
                  draftExerciseId = "dex_main",
                  sequenceIndex = 0,
                  exerciseVersionId = "ex_bench_v1",
                  stationSnapshot = StationSnapshot(),
                ),
              ),
            ),
          ),
        ),
      ),
    )

    store.upsertDraft(draft)
    val loaded = store.getActiveDraft()!!

    assertEquals("draft_main", loaded.draft.id)
    assertEquals(8, loaded.draft.effortSlider)
    assertEquals(DraftSetCountMode.AUTO, loaded.draft.setCountMode)
    assertTrue(loaded.draft.isEffortLocked)
    assertEquals(listOf("ms_1", "ms_2"), loaded.muscleSlots.map { it.id })
    assertEquals(MajorMuscleGroup.CHEST, loaded.muscleSlots[0].majorMuscleId)
    assertEquals(4, loaded.muscleSlots[1].targetWorkingSets)
    assertEquals(listOf("sec_single", "sec_ss"), loaded.sections.map { it.section.id })
    assertTrue(loaded.sections[1].section.isSupersetGroup)
    assertEquals(listOf("dex_a", "dex_b"), loaded.sections[1].exercises.map { it.exercise.id })
    assertEquals(CardioZone.ZONE_2, loaded.sections[1].exercises[1].exercise.targetZone)
    assertTrue(loaded.sections[1].exercises[1].exercise.isSetCountManuallyEdited)
    assertEquals("Low bench pin", loaded.sections[1].exercises[1].exercise.setupNotesOverride)
    assertEquals(listOf("set_b1", "set_b2"), loaded.sections[1].exercises[1].sets.map { it.id })

    val setB2 = loaded.sections[1].exercises[1].sets[1]
    assertTrue(setB2.isUnilateralSplit)
    assertEquals(10, setB2.actualReactiveLeft)
    assertEquals(CardioZone.ZONE_3_4, setB2.targetZone)
    assertEquals(mapOf(MetricDimension.DURATION to 30.0), setB2.pinnedValues)
    assertTrue(setB2.wasSwapped)
    assertEquals(2, setB2.predictionTier)
    assertTrue(setB2.isAnchorPinned)
    assertTrue(setB2.isReactivePinned)
    assertEquals(12.5, setB2.basePlannedAnchor!!, 1e-9)
    assertEquals(10, setB2.basePlannedReactive)
    assertEquals(12, setB2.plannedReactiveLeft)
    assertEquals(11, setB2.plannedReactiveRight)
    assertEquals(8, setB2.targetReactiveMin)
    assertEquals(12, setB2.targetReactiveMax)
  }

  @Test
  fun observeActiveDraftEmitsUpdatesReplacementsAndDeletion() = runBlocking {
    val emissions = Channel<DraftAggregate?>(Channel.UNLIMITED)
    val collectJob = launch(start = CoroutineStart.UNDISPATCHED) {
      store.observeActiveDraft().collect { emissions.send(it) }
    }

    withTimeout(10_000L) {
      assertNull(emissions.receive())

      val initialDraft = DraftAggregate(
        draft = Draft(
          id = "draft_1",
          state = DraftState.DRAFT,
          originType = OriginType.BLANK,
          originLocalDate = LocalDate.of(2026, 4, 11),
          startedAtUtc = 1_000L,
          lastActivityAtUtc = 1_000L,
        ),
        sections = emptyList(),
      )
      store.upsertDraft(initialDraft)
      val firstEmitted = emissions.receive()
      assertEquals("draft_1", firstEmitted?.draft?.id)

      val updatedSameId = initialDraft.copy(
        draft = initialDraft.draft.copy(state = DraftState.ACTIVE, effortSlider = 7),
      )
      store.upsertDraft(updatedSameId)
      val secondEmitted = emissions.receive()
      assertEquals(DraftState.ACTIVE, secondEmitted?.draft?.state)
      assertEquals(7, secondEmitted?.draft?.effortSlider)

      val replacementDraft = initialDraft.copy(
        draft = initialDraft.draft.copy(
          id = "draft_2",
          state = DraftState.PAUSED,
          originType = OriginType.COPY,
          copiedFromTemplateName = "Upper A",
        ),
      )
      store.upsertDraft(replacementDraft)
      val thirdEmitted = emissions.receive()
      assertEquals("draft_2", thirdEmitted?.draft?.id)
      assertEquals(DraftState.PAUSED, thirdEmitted?.draft?.state)

      store.deleteDraft("draft_2")
      assertNull(emissions.receive())
    }

    collectJob.cancel()
    assertNull(store.getActiveDraft())
  }
}
