package me.fru1t.gitgood.feature.datalab.overview

import app.cash.turbine.test
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.datalab.CatchUpSummary
import me.fru1t.gitgood.core.contracts.datalab.DataLabOverview
import me.fru1t.gitgood.core.contracts.datalab.HeatmapMuscleItem
import me.fru1t.gitgood.core.contracts.datalab.NonagonVertex
import me.fru1t.gitgood.core.contracts.datalab.ObserveDataLabUseCase
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.ContributionDaySummary
import me.fru1t.gitgood.core.contracts.workout.PinnedChartData
import me.fru1t.gitgood.core.model.CachedInsight
import me.fru1t.gitgood.core.model.ChartMetric
import me.fru1t.gitgood.core.model.ChartScopeType
import me.fru1t.gitgood.core.model.ChartSeriesSpec
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeObserveDataLabUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeRunLazyCatchUpUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DataLabOverviewViewModelTest {

  private fun createViewModel(
    observeDataLab: ObserveDataLabUseCase = FakeObserveDataLabUseCase(),
    prefsStore: FakePreferencesStore = FakePreferencesStore(),
    catchUp: FakeRunLazyCatchUpUseCase = FakeRunLazyCatchUpUseCase(),
    dispatcherProvider: FakeDispatcherProvider = FakeDispatcherProvider(StandardTestDispatcher()),
  ): DataLabOverviewViewModel = DataLabOverviewViewModel(
    observeDataLabUseCase = observeDataLab,
    preferencesStore = prefsStore,
    runLazyCatchUpUseCase = catchUp,
    dispatchers = dispatcherProvider,
  )

  @Test
  fun launchAndForeground_triggerLazyCatchUpAndEmitEmptyWhenZeroCommits() = runTest {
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

    vm.onEvent(DataLabOverviewUiEvent.OnForeground)
    advanceUntilIdle()
    assertEquals(2, catchUp.callCount)
  }

  @Test
  fun observeError_surfacesErrorAndRetries() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    var shouldThrow = true
    val delegate = FakeObserveDataLabUseCase()
    val flakyUseCase = object : ObserveDataLabUseCase by delegate {
      override fun observeOverview(): Flow<DataLabOverview> = flow {
        if (shouldThrow) throw IllegalStateException("Cache corrupted")
        emit(sampleOverview())
      }
    }

    val vm = createViewModel(
      observeDataLab = flakyUseCase,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    assertTrue(vm.uiState.value.loadState is UiLoadState.Error)

    shouldThrow = false
    vm.onEvent(DataLabOverviewUiEvent.RetryObserve)
    advanceUntilIdle()
    assertTrue(vm.uiState.value.loadState is UiLoadState.Success)
  }

  @Test
  fun catchUpFailure_surfacesNonBlockingBannerAndClearsOnRetry() = runTest {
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

    catchUp.nextResult = AppResult.Ok(CatchUpSummary())
    vm.onEvent(DataLabOverviewUiEvent.RetryCatchUp)
    advanceUntilIdle()
    assertEquals(null, vm.uiState.value.catchUpErrorMessage)
  }

  @Test
  fun heatmapLayerAndStickFigureToggle_updateStateAndPreferences() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observe = FakeObserveDataLabUseCase(initialOverview = sampleOverview())
    val prefs = FakePreferencesStore()
    val vm = createViewModel(
      observeDataLab = observe,
      prefsStore = prefs,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    val initial = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(HeatmapLayer.CAPACITY_GROWTH, initial.heatmapLayer)
    assertTrue(initial.heatmapMuscles.first().primaryValueLabel.startsWith("Cap"))

    vm.onEvent(DataLabOverviewUiEvent.HeatmapLayerSelected(HeatmapLayer.FATIGUE_READINESS))
    advanceUntilIdle()
    val fatigue = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(HeatmapLayer.FATIGUE_READINESS, fatigue.heatmapLayer)
    assertTrue(fatigue.heatmapMuscles.first().primaryValueLabel.startsWith("Fresh"))

    assertEquals(PlayerVisualMode.MALE, prefs.getPreferences().playerVisualMode)
    vm.onEvent(DataLabOverviewUiEvent.CyclePlayerVisualMode)
    advanceUntilIdle()
    assertEquals(PlayerVisualMode.FEMALE, prefs.getPreferences().playerVisualMode)
    vm.onEvent(DataLabOverviewUiEvent.CyclePlayerVisualMode)
    advanceUntilIdle()
    assertEquals(PlayerVisualMode.STICK, prefs.getPreferences().playerVisualMode)
    vm.onEvent(DataLabOverviewUiEvent.CyclePlayerVisualMode)
    advanceUntilIdle()
    assertEquals(PlayerVisualMode.MALE, prefs.getPreferences().playerVisualMode)
  }

  @Test
  fun navigationEvents_emitTypedNavRoutes() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observe = FakeObserveDataLabUseCase(initialOverview = sampleOverview())
    val vm = createViewModel(
      observeDataLab = observe,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.effects.test {
      vm.onEvent(DataLabOverviewUiEvent.MuscleClicked(MajorMuscleGroup.BACK))
      assertEquals(
        DataLabOverviewUiEffect.Navigate(NavRoute.MuscleDeepDive(MajorMuscleGroup.BACK)),
        awaitItem(),
      )

      val day = LocalDate.of(2026, 1, 14)
      vm.onEvent(DataLabOverviewUiEvent.ContributionDayClicked(day))
      assertEquals(
        DataLabOverviewUiEffect.Navigate(NavRoute.WorkoutHistory(filterLocalDate = "2026-01-14")),
        awaitItem(),
      )

      vm.onEvent(DataLabOverviewUiEvent.PastRewindsClicked)
      assertEquals(DataLabOverviewUiEffect.Navigate(NavRoute.QuarterlyRewind()), awaitItem())

      vm.onEvent(DataLabOverviewUiEvent.ManageRecoveryClicked)
      assertEquals(DataLabOverviewUiEffect.Navigate(NavRoute.RecoveryWindowManager()), awaitItem())

      vm.onEvent(DataLabOverviewUiEvent.NewCustomChartClicked)
      assertEquals(DataLabOverviewUiEffect.Navigate(NavRoute.CustomChartBuilder(null)), awaitItem())

      vm.onEvent(DataLabOverviewUiEvent.EditChartClicked("c1"))
      assertEquals(DataLabOverviewUiEffect.Navigate(NavRoute.CustomChartBuilder("c1")), awaitItem())
    }
  }

  @Test
  fun chartActionsAndInsightDismissal_invokeUseCaseAndConfirmDelete() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observe = FakeObserveDataLabUseCase(initialOverview = sampleOverview())
    val vm = createViewModel(
      observeDataLab = observe,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(DataLabOverviewUiEvent.MovePinnedChart("c2", -1))
    vm.onEvent(DataLabOverviewUiEvent.ToggleChartPinned("c1", false))
    vm.onEvent(DataLabOverviewUiEvent.DismissInsightClicked("ins_1"))
    advanceUntilIdle()

    assertTrue("reorderPinnedCharts([c2, c1])" in observe.recordedActions)
    assertTrue("setChartPinned(c1, false)" in observe.recordedActions)
    assertTrue("dismissInsight(ins_1)" in observe.recordedActions)

    vm.onEvent(DataLabOverviewUiEvent.RequestDeleteChart("c1", "Chest Cap"))
    assertEquals("c1", vm.uiState.value.pendingDeleteChartId)
    vm.onEvent(DataLabOverviewUiEvent.ConfirmDeleteChart)
    advanceUntilIdle()
    assertEquals(null, vm.uiState.value.pendingDeleteChartId)
    assertTrue("deleteCustomChart(c1)" in observe.recordedActions)
  }

  private fun sampleOverview(): DataLabOverview {
    val c1 = CustomChartConfig(
      id = "c1",
      title = "Chest Cap",
      primarySeries = ChartSeriesSpec(ChartMetric.CAPACITY, ChartScopeType.MUSCLE, "CHEST"),
      pinnedToToday = true,
      pinOrder = 0,
    )
    val c2 = CustomChartConfig(
      id = "c2",
      title = "Weekly XP",
      primarySeries = ChartSeriesSpec(ChartMetric.XP, ChartScopeType.ATHLETE),
      pinnedToToday = true,
      pinOrder = 1,
    )
    return DataLabOverview(
      nonagonVertices = listOf(
        NonagonVertex(MajorMuscleGroup.CHEST, 12.0, 0.25, 0.13, 1.4, true),
      ),
      pushPullRatio = 1.15,
      posteriorQuadsRatio = 0.95,
      heatmapMuscles = listOf(
        HeatmapMuscleItem(
          muscleId = MajorMuscleGroup.CHEST,
          capacity42d = 12.0,
          acute7d = 10.0,
          freshness = 0.82,
          neglectRatio = 0.83,
          neglectState = NeglectState.NONE,
          isColdStart = false,
          isInjuryFlagged = false,
        ),
      ),
      playerVisualMode = PlayerVisualMode.MALE,
      contributionDays = listOf(
        ContributionDaySummary(
          localDate = SyntheticFixtures.DEFAULT_DATE,
          commitCount = 1,
          dailySystemicLoad = 3.5,
          dailyXpAwarded = 220,
        ),
      ),
      archivedRewindsCount = 2,
      pinnedCharts = listOf(
        PinnedChartData(c1, emptyList()),
        PinnedChartData(c2, emptyList()),
      ),
      savedCharts = listOf(c1, c2),
      insights = listOf(
        CachedInsight(
          id = "ins_1",
          ruleId = "rule_rest",
          title = "Longer Rest Boosts Output",
          summary = "2+ min rest outperforms <90s by 12%.",
          bucketAN = 12,
          bucketBN = 14,
          metricDelta = 12.0,
          dismissed = false,
          computedAtUtc = SyntheticFixtures.DEFAULT_UTC_MILLIS,
        ),
      ),
      totalCommitsCount = 12,
    )
  }
}
