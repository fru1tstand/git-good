package me.fru1t.gitgood.feature.debrief.viewmodel

import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.debrief.DebriefSnapshot
import me.fru1t.gitgood.core.contracts.debrief.MuscleLoadPercentItem
import me.fru1t.gitgood.core.contracts.debrief.ObserveDebriefUseCase
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeCalibrationStore
import me.fru1t.gitgood.core.testing.usecase.FakeFinalizeSegmentUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeMarkLootboxOpenedUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveDebriefUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeSaveDebriefInputUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.debrief.DebriefTestFixtures.createViewModel
import me.fru1t.gitgood.feature.debrief.DebriefTestFixtures.finalizedSnapshot
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEffect
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DebriefViewModelFinalizedTest {

  @Test
  fun lootboxRevealAndSkip_callMarkOpenedOnlyWhenUnopened() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observeUseCase = FakeObserveDebriefUseCase(finalizedSnapshot(lootboxOpened = false))
    val markLootboxUseCase = FakeMarkLootboxOpenedUseCase()
    val vm = createViewModel(
      observeUseCase = observeUseCase,
      markLootboxUseCase = markLootboxUseCase,
      mode = DebriefLaunchMode.PENDING_LOOTBOX,
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    vm.onEvent(DebriefUiEvent.RevealLootChest)
    advanceUntilIdle()

    assertEquals(listOf("seg_1"), markLootboxUseCase.recordedSegmentIds)
    val afterReveal = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(afterReveal.lootboxOpened)
    assertTrue(afterReveal.lootRevealExpanded)

    // Second tap does not re-invoke markOpened
    vm.onEvent(DebriefUiEvent.SkipLootChest)
    advanceUntilIdle()
    assertEquals(listOf("seg_1"), markLootboxUseCase.recordedSegmentIds)
  }

  @Test
  fun lootboxSkip_callsMarkOpened() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observeUseCase = FakeObserveDebriefUseCase(finalizedSnapshot(lootboxOpened = false))
    val markLootboxUseCase = FakeMarkLootboxOpenedUseCase()
    val vm = createViewModel(
      observeUseCase = observeUseCase,
      markLootboxUseCase = markLootboxUseCase,
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    vm.onEvent(DebriefUiEvent.SkipLootChest)
    advanceUntilIdle()

    assertEquals(listOf("seg_1"), markLootboxUseCase.recordedSegmentIds)
    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(content.lootboxOpened)
    assertFalse(content.lootRevealExpanded)
  }

  @Test
  fun historyReplay_isReadOnlyAndNavigatesToAmendOrCommitDetail() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observeUseCase = FakeObserveDebriefUseCase(finalizedSnapshot(lootboxOpened = true))
    val saveUseCase = FakeSaveDebriefInputUseCase()
    val finalizeUseCase = FakeFinalizeSegmentUseCase()
    val vm = createViewModel(
      observeUseCase = observeUseCase,
      saveUseCase = saveUseCase,
      finalizeUseCase = finalizeUseCase,
      mode = DebriefLaunchMode.HISTORY_REPLAY,
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      val content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertTrue(content.isReadOnlyHistory)

      // Read-only guard ignores debrief mutations
      vm.onEvent(DebriefUiEvent.SelectSentiment(WorkoutSentiment.DRAINED))
      vm.onEvent(DebriefUiEvent.CloseDebriefAndFinalize)
      advanceUntilIdle()
      assertTrue(saveUseCase.recordedSaves.isEmpty())
      assertTrue(finalizeUseCase.recordedSegmentIds.isEmpty())

      vm.onEvent(DebriefUiEvent.AmendCommitClicked)
      assertEquals(
        DebriefUiEffect.NavigateToCommitDetail(commitId = "commit_1", startInAmendMode = true),
        awaitItem(),
      )

      vm.onEvent(DebriefUiEvent.DoneClicked)
      assertEquals(
        DebriefUiEffect.NavigateToCommitDetail(commitId = "commit_1", startInAmendMode = false),
        awaitItem(),
      )
    }
  }

  @Test
  fun calibrationDrawerAndSegmentSwitcherAndSoleZeroRepAndEmptyState() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val calStore = FakeCalibrationStore(
      initialSnapshot = CalibrationSnapshot(
        exerciseCalibrations = listOf(
          ExerciseCalibration(
            exerciseId = "ex_press_1",
            pinnedTupleKey = "",
            ke = 0.044,
            sessionCount = 3,
            updatedAtUtc = SyntheticFixtures.DEFAULT_UTC_MILLIS,
          ),
        ),
      ),
    )
    val observeUseCase = FakeObserveDebriefUseCase(
      finalizedSnapshot(
        segmentId = "seg_1",
        isSoleZeroRep = true,
        totalSegments = 2,
        availableSegmentIds = listOf("seg_1", "seg_2"),
      ),
    )
    val vm = createViewModel(
      observeUseCase = observeUseCase,
      calibrationStore = calStore,
      mode = DebriefLaunchMode.LIVE,
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      val content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertTrue(content.isSoleZeroRepCommit)
      assertEquals(0, content.lootChest?.totalXpDelta)
      assertEquals("±15% (Early)", content.calibrationDiffItems.first().clampBandLabel)

      vm.onEvent(DebriefUiEvent.OpenCalibrationDiffDrawer)
      advanceUntilIdle()
      assertTrue((vm.uiState.value.loadState as UiLoadState.Success).data.calibrationDiffDrawerOpen)

      vm.onEvent(DebriefUiEvent.CloseCalibrationDiffDrawer)
      advanceUntilIdle()
      assertFalse((vm.uiState.value.loadState as UiLoadState.Success).data.calibrationDiffDrawerOpen)

      vm.onEvent(DebriefUiEvent.SelectSegment("seg_2"))
      advanceUntilIdle()
      assertTrue(observeUseCase.recordedObservations.contains("commit_1" to "seg_2"))

      vm.onEvent(DebriefUiEvent.DoneClicked)
      assertEquals(DebriefUiEffect.NavigateToTodayHub, awaitItem())
    }

    observeUseCase.snapshotFlow.value = null
    advanceUntilIdle()
    assertTrue(vm.uiState.value.loadState is UiLoadState.Empty)
  }

  @Test
  fun observationError_surfacesUiLoadStateError() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val failingObserve = object : ObserveDebriefUseCase {
      override fun observe(commitId: String, segmentId: String): Flow<DebriefSnapshot?> = flow {
        error("DB failure")
      }
    }
    val vm = createViewModel(
      observeUseCase = failingObserve,
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()
    assertTrue(vm.uiState.value.loadState is UiLoadState.Error)
  }

  @Test
  fun finalizedMapping_populatesNonagonBeforeAfterSkillBadgesAndDeepDiveNavigation() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val snapshot = finalizedSnapshot(lootboxOpened = false).copy(
      muscleLoadPercents = listOf(
        MuscleLoadPercentItem(
          muscleId = MajorMuscleGroup.CHEST,
          sessionLoad = 1.35,
          expectedLoad = 1.10,
          percentOfExpected = 123.0,
          isCapacityHigh = true,
        ),
      ),
      capacityHighMuscles = listOf(MajorMuscleGroup.CHEST),
    )
    val observeUseCase = FakeObserveDebriefUseCase(snapshot)
    val vm = createViewModel(
      observeUseCase = observeUseCase,
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      val content = (vm.uiState.value.loadState as UiLoadState.Success).data
      val chestBefore = content.nonagonBeforeScores.getValue(MajorMuscleGroup.CHEST)
      val chestAfter = content.nonagonAfterScores.getValue(MajorMuscleGroup.CHEST)
      assertTrue(chestAfter > chestBefore)
      assertEquals(1, content.trainedMuscleBadges.size)
      assertEquals(MajorMuscleGroup.CHEST, content.trainedMuscleBadges.first().muscleId)
      assertTrue(content.trainedMuscleBadges.first().isCapacityHigh)
      assertEquals("+10.0%", content.calibrationDiffItems.first().keDeltaLabel)

      vm.onEvent(DebriefUiEvent.TapMuscleRow(MajorMuscleGroup.CHEST))
      assertEquals(
        DebriefUiEffect.NavigateToMuscleDeepDive(MajorMuscleGroup.CHEST, null),
        awaitItem(),
      )

      vm.onEvent(DebriefUiEvent.TapExerciseRow(MajorMuscleGroup.CHEST, "ex_press_1"))
      assertEquals(
        DebriefUiEffect.NavigateToMuscleDeepDive(MajorMuscleGroup.CHEST, "ex_press_1"),
        awaitItem(),
      )
    }
  }
}
