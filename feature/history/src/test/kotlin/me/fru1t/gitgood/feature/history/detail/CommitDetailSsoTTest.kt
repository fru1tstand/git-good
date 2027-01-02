package me.fru1t.gitgood.feature.history.detail

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FrozenLoads
import me.fru1t.gitgood.core.model.FrozenMuscleLoad
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.PrFlags
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitIncrementSteps
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.components.MuscleSetCount
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeBranchTemplateStore
import me.fru1t.gitgood.core.testing.store.FakeCommitStore
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakeLedgerStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeAmendCommitUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeCopyCommitToDraftUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeDeleteCommitUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CommitDetailSsoTTest {

  @Test
  fun amendUnilateralExercise_autoDefaultsLrSplitAndHardwareSnapshot_andPaceFormatsCorrectly() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val base = SyntheticFixtures.commitAggregate(commitId = "c_uni", setCount = 1)
    val (uniEx, uniVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_db_curl",
      canonicalName = "Synthetic Dumbbell Curl",
      equipmentType = EquipmentType.DUMBBELL,
      defaultLoadMode = LoadMode.INDEPENDENT_PER_SIDE,
      defaultImplementCount = 2,
    )
    val (ergEx, ergVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_erg_row",
      canonicalName = "Synthetic Erg Row",
      equipmentType = EquipmentType.ROWING_MACHINE,
      profile = MeasurementProfile.P06,
    )
    val dbPreset = SyntheticFixtures.stationPreset(
      id = "preset_db_pair",
      name = "Dumbbell Pair",
      stepsByUnit = mapOf(InputUnit.LB to UnitIncrementSteps(fine = 2.5, large = 5.0)),
    )
    val firstSecAgg = base.segments.first().sections.first()
    val firstExAgg = firstSecAgg.exercises.first()
    val ergSet = firstExAgg.sets.first().copy(
      id = "cs_erg",
      exerciseVersionId = ergVer.id,
      rawAnchor = 4.0,
      rawReactive = 720,
      stationSnapshot = StationSnapshot(inputUnit = InputUnit.LB),
      effectiveLoadSi = 0.0,
    )
    val ergCommitEx = firstExAgg.exercise.copy(
      id = "ce_erg",
      exerciseId = ergEx.uuid,
      exerciseVersionId = ergVer.id,
      canonicalNameSnapshot = ergEx.canonicalName,
    )
    val ergCommit = base.copy(
      segments = listOf(
        base.segments.first().copy(
          sections = listOf(
            firstSecAgg.copy(
              exercises = listOf(
                firstExAgg.copy(
                  exercise = ergCommitEx,
                  sets = listOf(ergSet),
                ),
              ),
            ),
          ),
        ),
      ),
    )
    val uniWithPreset = uniEx.copy(defaultStationPresetId = dbPreset.id)
    val vm = CommitDetailViewModel(
      commitStore = FakeCommitStore(initialCommits = listOf(ergCommit)),
      ledgerStore = FakeLedgerStore(),
      exerciseStore = FakeExerciseStore(
        initialExercises = listOf(uniWithPreset, ergEx),
        initialVersions = listOf(uniVer, ergVer),
        initialFamilies = listOf(SyntheticFixtures.exerciseFamily()),
        initialPresets = listOf(dbPreset),
      ),
      branchTemplateStore = FakeBranchTemplateStore(),
      preferencesStore = FakePreferencesStore(),
      amendCommitUseCase = FakeAmendCommitUseCase(),
      deleteCommitUseCase = FakeDeleteCommitUseCase(),
      copyCommitToDraftUseCase = FakeCopyCommitToDraftUseCase(),
      clockProvider = FakeClockProvider(),
      dispatchers = FakeDispatcherProvider(dispatcher),
      savedStateHandle = SavedStateHandle(mapOf("commitId" to "c_uni", "startInAmendMode" to true)),
    )
    advanceUntilIdle()

    val initial = (vm.uiState.value.loadState as UiLoadState.Success).data
    val readSet = initial.segments.first().sections.first().exercises.first().sets.first()
    assertEquals("6:42", readSet.anchorValueLabel)
    assertEquals("/mi", readSet.anchorUnitLabel)
    assertEquals("12:00", readSet.reactiveValueLabel)
    assertFalse(readSet.showEffectiveLoadHint)

    val mphMapped = CommitDetailSetMapper.mapSet(
      set = ergSet,
      setNumber = 1,
      unitSystem = UnitSystem.IMPERIAL,
      exDetail = ExerciseWithActiveVersion(
        exercise = ergEx.copy(preferredSpeedUnit = SpeedDisplayUnit.MPH),
        activeVersion = ergVer,
        family = SyntheticFixtures.exerciseFamily(),
      ),
    )
    assertEquals("8.9", mphMapped.anchorValueLabel)
    assertEquals("mph", mphMapped.anchorUnitLabel)

    val segId = initial.amendDraft!!.segments.first().segmentId
    vm.onEvent(CommitDetailUiEvent.AmendRequestAddExercise(segId))
    vm.onEvent(CommitDetailUiEvent.OnExerciseSelected("ex_db_curl"))
    advanceUntilIdle()

    val updated = (vm.uiState.value.loadState as UiLoadState.Success).data
    val addedEx = updated.amendDraft!!.segments.first().sections.last().exercises.first()
    val addedSet = addedEx.sets.first()
    assertTrue(addedSet.isUnilateralSplit)
    assertEquals(LoadMode.INDEPENDENT_PER_SIDE, addedSet.stationSnapshot.loadMode)
    assertEquals(2, addedSet.stationSnapshot.implementCount)
    assertEquals(2.5, addedSet.stationSnapshot.incrementStep, 0.001)
  }

  @Test
  fun commitDetailSetMapper_formatsBodyweightInvolvedLoadsWithoutParens() {
    val (pullupEx, pullupVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_pullup",
      canonicalName = "Synthetic Pull-Up",
      bodyweightFraction = 1.0,
    )
    val exDetail = ExerciseWithActiveVersion(
      exercise = pullupEx,
      activeVersion = pullupVer,
      family = SyntheticFixtures.exerciseFamily(),
    )

    fun mapBw(rawAnchor: Double, fraction: Double): CommitSetDisplayUi {
      val set = CommitSet(
        id = "cs_bw",
        commitExerciseId = "ce_bw",
        sequenceIndex = 0,
        exerciseVersionId = pullupVer.id,
        rawAnchor = rawAnchor,
        rawReactive = 8,
        stationSnapshot = StationSnapshot(
          bodyweightFraction = fraction,
          inputUnit = InputUnit.LB,
        ),
        effectiveLoadSi = 80.0,
        completedAtUtc = SyntheticFixtures.DEFAULT_UTC_MILLIS,
      )
      return CommitDetailSetMapper.mapSet(
        set = set,
        setNumber = 1,
        unitSystem = UnitSystem.IMPERIAL,
        exDetail = exDetail,
      )
    }

    val plainBw = mapBw(rawAnchor = 0.0, fraction = 1.0)
    assertEquals("BW", plainBw.anchorValueLabel)
    assertEquals("", plainBw.anchorUnitLabel)
    assertEquals("BW", plainBw.rawLabel)

    val addedBw = mapBw(rawAnchor = 25.0, fraction = 1.0)
    assertEquals("BW + 25", addedBw.anchorValueLabel)
    assertEquals("lb", addedBw.anchorUnitLabel)
    assertEquals("BW + 25 lb", addedBw.rawLabel)

    val assistedBw = mapBw(rawAnchor = -30.0, fraction = 1.0)
    assertEquals("BW - 30", assistedBw.anchorValueLabel)
    assertEquals("lb", assistedBw.anchorUnitLabel)
    assertEquals("BW - 30 lb", assistedBw.rawLabel)

    val fractionalBw = mapBw(rawAnchor = 0.0, fraction = 0.65)
    assertEquals("65% BW", fractionalBw.anchorValueLabel)
    assertEquals("", fractionalBw.anchorUnitLabel)
    assertEquals("65% BW", fractionalBw.rawLabel)
  }

  @Test
  fun commitDetailUiMapper_computesWorkingMuscleSetCountsPrAndPeakSets() {
    val (chestEx, chestVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_chest",
      canonicalName = "Bench",
      ratios = MajorSubregionRatios(majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0)),
    )
    val (backEx, backVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_back",
      canonicalName = "Row",
      ratios = MajorSubregionRatios(majorWeights = mapOf(MajorMuscleGroup.BACK to 1.0)),
    )
    val fam = SyntheticFixtures.exerciseFamily()
    val base = SyntheticFixtures.commitAggregate(commitId = "c_muscles", workoutTemplateId = null, setCount = 2)
    val sec0 = base.segments.first().sections.first()
    val ex0 = sec0.exercises.first()
    val warmupSet = ex0.sets.first().copy(
      id = "cs_w",
      exerciseVersionId = chestVer.id,
      attributes = SetAttributes(warmup = true),
    )
    val workingChestSet = ex0.sets.last().copy(
      id = "cs_c1",
      exerciseVersionId = chestVer.id,
      prFlags = PrFlags(setOf(PrType.ESTIMATED_MAX)),
    )
    val chestExAgg = ex0.copy(
      exercise = ex0.exercise.copy(id = "ce_c", exerciseId = chestEx.uuid, exerciseVersionId = chestVer.id),
      sets = listOf(warmupSet, workingChestSet),
    )
    val backExAgg = ex0.copy(
      exercise = ex0.exercise.copy(id = "ce_b", exerciseId = backEx.uuid, exerciseVersionId = backVer.id),
      sets = listOf(
        ex0.sets.first().copy(id = "cs_b1", exerciseVersionId = backVer.id),
        ex0.sets.last().copy(id = "cs_b2", exerciseVersionId = backVer.id),
      ),
    )
    val aggregate = base.copy(
      segments = listOf(
        base.segments.first().copy(
          segment = base.segments.first().segment.copy(
            frozenLoads = FrozenLoads(
              muscleLoads = listOf(
                FrozenMuscleLoad(MajorMuscleGroup.CHEST, 20.0, 15.0, isCapacityHigh = true),
                FrozenMuscleLoad(MajorMuscleGroup.BACK, 18.0, 22.0, isCapacityHigh = false),
              ),
            ),
          ),
          sections = listOf(sec0.copy(exercises = listOf(chestExAgg, backExAgg))),
        ),
      ),
    )
    val content = CommitDetailUiMapper.mapToReadContent(
      aggregate = aggregate,
      ledgerEntries = emptyList(),
      branchNames = emptyMap(),
      templateNames = emptyMap(),
      unitSystem = UnitSystem.IMPERIAL,
      currentSeasonId = SeasonId.fromLocalDate(aggregate.commit.localDate),
      exercisesById = mapOf(
        chestEx.uuid to ExerciseWithActiveVersion(chestEx, chestVer, fam),
        backEx.uuid to ExerciseWithActiveVersion(backEx, backVer, fam),
      ),
    )

    val seg = content.segments.single()
    assertEquals(
      listOf(
        MuscleSetCount(MajorMuscleGroup.BACK, 2),
        MuscleSetCount(MajorMuscleGroup.CHEST, 1),
      ),
      seg.muscleSetCounts,
    )
    assertEquals(setOf(MajorMuscleGroup.CHEST), seg.prMuscles)
    assertEquals(setOf(MajorMuscleGroup.CHEST), seg.peakMuscles)
  }
}
