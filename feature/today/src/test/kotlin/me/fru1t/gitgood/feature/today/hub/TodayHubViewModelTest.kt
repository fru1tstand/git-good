package me.fru1t.gitgood.feature.today.hub

import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.datalab.CatchUpSummary
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.ActiveBranchSummary
import me.fru1t.gitgood.core.contracts.workout.BranchCycleTemplateItem
import me.fru1t.gitgood.core.contracts.workout.DraftSummary
import me.fru1t.gitgood.core.contracts.workout.MuscleHubSummary
import me.fru1t.gitgood.core.contracts.workout.ObserveTodayHubUseCase
import me.fru1t.gitgood.core.contracts.workout.TodayHubSnapshot
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.DerivedDraftState
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.gateway.FakeTimerServiceController
import me.fru1t.gitgood.core.testing.store.FakeCommitStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeObserveCharacterUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveDataLabUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveTodayHubUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeRunLazyCatchUpUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeStartDraftUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.WormholeTransitionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TodayHubViewModelTest {

  private fun createViewModel(
    catchUp: FakeRunLazyCatchUpUseCase = FakeRunLazyCatchUpUseCase(),
    observeTodayHub: ObserveTodayHubUseCase = FakeObserveTodayHubUseCase(),
    startDraft: FakeStartDraftUseCase = FakeStartDraftUseCase(),
    timer: FakeTimerServiceController = FakeTimerServiceController(),
    dispatcherProvider: FakeDispatcherProvider = FakeDispatcherProvider(StandardTestDispatcher()),
  ): TodayHubViewModel = TodayHubViewModel(
    runLazyCatchUpUseCase = catchUp,
    observeTodayHubUseCase = observeTodayHub,
    startDraftUseCase = startDraft,
    observeDataLabUseCase = FakeObserveDataLabUseCase(),
    observeCharacterUseCase = FakeObserveCharacterUseCase(),
    preferencesStore = FakePreferencesStore(),
    commitStore = FakeCommitStore(),
    timerServiceController = timer,
    clockProvider = FakeClockProvider(),
    dispatchers = dispatcherProvider,
  )

  @Test
  fun launchAndForeground_triggerLazyCatchUpAndEmitEmptyWhenFirstLaunch() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val catchUp = FakeRunLazyCatchUpUseCase()
    val vm = createViewModel(
      catchUp = catchUp,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    assertTrue(vm.uiState.value.loadState is UiLoadState.Loading)
    advanceUntilIdle()

    assertEquals(1, catchUp.callCount)
    assertTrue(vm.uiState.value.loadState is UiLoadState.Empty)

    vm.onEvent(TodayHubUiEvent.OnForeground)
    advanceUntilIdle()
    assertEquals(2, catchUp.callCount)
  }

  @Test
  fun observeError_surfacesErrorAndRetries() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    var shouldThrow = true
    val flakyHub = object : ObserveTodayHubUseCase {
      override fun observe(): Flow<TodayHubSnapshot> = flow {
        if (shouldThrow) throw IllegalStateException("DB read failed")
        emit(FakeObserveTodayHubUseCase.defaultSnapshot())
      }
    }
    val vm = createViewModel(
      observeTodayHub = flakyHub,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    assertTrue(vm.uiState.value.loadState is UiLoadState.Error)

    shouldThrow = false
    vm.onEvent(TodayHubUiEvent.RetryObserve)
    advanceUntilIdle()
    assertTrue(vm.uiState.value.loadState is UiLoadState.Empty)
  }

  @Test
  fun catchUpError_populatesBannerWithoutBlockingHub() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val catchUp = FakeRunLazyCatchUpUseCase(
      nextResult = AppResult.Err(AppError.StorageCorrupt("Catchup failed")),
    )
    val vm = createViewModel(
      catchUp = catchUp,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    assertEquals("Catchup failed", vm.uiState.value.catchUpErrorMessage)
    assertTrue(vm.uiState.value.loadState is UiLoadState.Empty)

    catchUp.nextResult = AppResult.Ok(CatchUpSummary())
    vm.onEvent(TodayHubUiEvent.RetryCatchUp)
    advanceUntilIdle()
    assertEquals(null, vm.uiState.value.catchUpErrorMessage)
  }

  @Test
  fun primaryAction_routesByDerivedDraftStateAndResumesPausedTimer() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val hub = FakeObserveTodayHubUseCase()
    val timer = FakeTimerServiceController()
    val vm = createViewModel(
      observeTodayHub = hub,
      timer = timer,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      vm.onEvent(TodayHubUiEvent.PrimaryWorkoutActionClicked)
      assertEquals(TodayHubUiEffect.Navigate(NavRoute.TemplatePicker()), awaitItem())

      hub.snapshotFlow.value = hub.snapshotFlow.value.copy(
        draftSummary = DraftSummary(
          draftId = "d_paused",
          derivedState = DerivedDraftState.PAUSED,
          templateName = "Upper A",
          originLocalDate = SyntheticFixtures.DEFAULT_DATE,
          completedSets = 2,
          totalSets = 6,
        ),
      )
      advanceUntilIdle()
      vm.onEvent(TodayHubUiEvent.PrimaryWorkoutActionClicked)
      assertEquals(TodayHubUiEffect.Navigate(NavRoute.ActiveWorkout), awaitItem())
      assertTrue(timer.recordedCommands.contains("resumeFromHub()"))

      hub.snapshotFlow.value = hub.snapshotFlow.value.copy(
        draftSummary = DraftSummary(
          draftId = "d_stale",
          derivedState = DerivedDraftState.STALE,
          templateName = "Lower A",
          originLocalDate = SyntheticFixtures.DEFAULT_DATE.minusDays(2),
          completedSets = 1,
          totalSets = 4,
        ),
      )
      advanceUntilIdle()
      vm.onEvent(TodayHubUiEvent.PrimaryWorkoutActionClicked)
      assertEquals(
        TodayHubUiEffect.Navigate(NavRoute.StaleDraftModal("d_stale")),
        awaitItem(),
      )
    }
  }

  @Test
  fun characterSummary_mapsLifetimeXpAndIntegerConsecutiveWorkoutDaysStreak() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val base = FakeObserveTodayHubUseCase.defaultSnapshot()
    val hub = FakeObserveTodayHubUseCase(
      base.copy(
        characterSummary = base.characterSummary.copy(
          seasonalLevel = 2,
          seasonalXp = 320,
          seasonalXpToNext = 1200,
          lifetimeLevel = 5,
          lifetimeXp = 740,
          lifetimeXpToNext = 2400,
          effectiveStreakDisplay = 2.0,
          consecutiveWorkoutDays = 19,
        ),
      ),
    )
    val vm = createViewModel(
      observeTodayHub = hub,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    val summary = (vm.uiState.value.loadState as UiLoadState.Success).data.characterSummary
    assertEquals(740, summary.lifetimeXp)
    assertEquals(2400, summary.lifetimeXpToNext)
    assertEquals(19, summary.consecutiveWorkoutDays)
    assertEquals("19d streak", summary.streakLabel)
  }

  @Test
  fun muscleMapper_mapsPerMuscleLevelsXpColdStart100AndAggregatesArms() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val base = FakeObserveTodayHubUseCase.defaultSnapshot()
    val customMuscles = MajorMuscleGroup.entries.map { group ->
      when (group) {
        MajorMuscleGroup.CHEST -> MuscleHubSummary(group, 0.0, 0.0, 0.0, 0.0, NeglectState.NONE, isColdStart = true)
        MajorMuscleGroup.BACK -> MuscleHubSummary(group, 0.0, 0.0, 0.0, 0.75, NeglectState.NONE, isColdStart = false)
        MajorMuscleGroup.BICEPS -> MuscleHubSummary(group, 20.0, 1.0, 5.0, 0.0, NeglectState.NONE, false, 8, 60, 200, 18, 120, 400, 80f)
        MajorMuscleGroup.TRICEPS -> MuscleHubSummary(group, 20.0, 1.0, 8.0, 0.0, NeglectState.NONE, false, 10, 90, 220, 22, 180, 420, 60f)
        MajorMuscleGroup.FOREARMS -> MuscleHubSummary(group, 10.0, 0.8, 2.0, 0.0, NeglectState.WARNING, false, 6, 30, 180, 14, 90, 380, 70f)
        else -> MuscleHubSummary(group, 15.0, 0.9, 0.0, 0.0, NeglectState.NONE, false, 4, 20, 120, 9, 50, 150, 100f)
      }
    }
    val hub = FakeObserveTodayHubUseCase(
      base.copy(
        characterSummary = base.characterSummary.copy(
          seasonalLevel = 2,
          seasonalXp = 120,
          muscleSummaries = customMuscles,
        ),
      ),
    )
    val vm = createViewModel(observeTodayHub = hub, dispatcherProvider = FakeDispatcherProvider(dispatcher))

    advanceUntilIdle()
    val byId = (vm.uiState.value.loadState as UiLoadState.Success).data.characterSummary.muscles.associateBy { it.muscleId }
    assertEquals(100f, byId.getValue(MajorMuscleGroup.CHEST).freshnessPct)
    assertEquals(75f, byId.getValue(MajorMuscleGroup.BACK).freshnessPct)
    assertEquals(8, byId.getValue(MajorMuscleGroup.BICEPS).seasonalLevel)
    assertEquals(18, byId.getValue(MajorMuscleGroup.BICEPS).lifetimeLevel)

    val arms = TodayHubMuscleMapper.aggregateArmsNode(byId)
    assertEquals("Arms", arms.label)
    assertEquals(8, arms.seasonalLevel)
    assertEquals(18, arms.lifetimeLevel)
    assertEquals(180, arms.seasonalXp)
    assertEquals(600, arms.seasonalXpToNext)
    assertEquals(NeglectState.WARNING, arms.neglectState)
    assertEquals(70f, arms.freshnessPct)
  }

  @Test
  fun quickLaunch_emitsStartWorkoutWormholeWhileActivePrimaryActionKeepsResumeDefault() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val base = FakeObserveTodayHubUseCase.defaultSnapshot()
    val hub = FakeObserveTodayHubUseCase(
      base.copy(
        activeBranchSummary = ActiveBranchSummary(
          branchId = "br_1",
          name = "PPL",
          cycleId = "cy_1",
          sequenceIntact = true,
          templates = listOf(BranchCycleTemplateItem("tpl_1", "Push", CycleTemplateStatus.PENDING)),
          nextExpected = BranchCycleTemplateItem("tpl_1", "Push", CycleTemplateStatus.PENDING),
        ),
      ),
    )
    val startDraft = FakeStartDraftUseCase()
    val vm = createViewModel(
      observeTodayHub = hub,
      startDraft = startDraft,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      vm.onEvent(TodayHubUiEvent.NextExpectedQuickLaunchClicked("tpl_1"))
      advanceUntilIdle()
      assertEquals(
        TodayHubUiEffect.Navigate(NavRoute.ActiveWorkout, wormholeKind = WormholeTransitionKind.START_WORKOUT),
        awaitItem(),
      )

      hub.snapshotFlow.value = hub.snapshotFlow.value.copy(
        draftSummary = DraftSummary(
          draftId = "d_active",
          derivedState = DerivedDraftState.ACTIVE,
          templateName = "Push",
          originLocalDate = SyntheticFixtures.DEFAULT_DATE,
          completedSets = 1,
          totalSets = 4,
        ),
      )
      advanceUntilIdle()
      vm.onEvent(TodayHubUiEvent.PrimaryWorkoutActionClicked)
      assertEquals(
        TodayHubUiEffect.Navigate(NavRoute.ActiveWorkout, wormholeKind = null),
        awaitItem(),
      )
    }
  }
}
