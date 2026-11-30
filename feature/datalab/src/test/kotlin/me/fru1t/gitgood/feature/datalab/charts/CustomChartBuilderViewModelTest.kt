package me.fru1t.gitgood.feature.datalab.charts

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.datalab.ChartDataPoint
import me.fru1t.gitgood.core.contracts.datalab.ChartSeriesData
import me.fru1t.gitgood.core.model.ChartAxisMode
import me.fru1t.gitgood.core.model.ChartMetric
import me.fru1t.gitgood.core.model.ChartScopeType
import me.fru1t.gitgood.core.model.ChartSeriesSpec
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeAnalyticsChartStore
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeObserveDataLabUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CustomChartBuilderViewModelTest {

  private fun createViewModel(
    observeDataLab: FakeObserveDataLabUseCase = FakeObserveDataLabUseCase(),
    chartStore: FakeAnalyticsChartStore = FakeAnalyticsChartStore(),
    exerciseStore: FakeExerciseStore = createExerciseStore(),
    prefsStore: FakePreferencesStore = FakePreferencesStore(),
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
    dispatcherProvider: FakeDispatcherProvider = FakeDispatcherProvider(StandardTestDispatcher()),
  ): CustomChartBuilderViewModel = CustomChartBuilderViewModel(
    observeDataLabUseCase = observeDataLab,
    analyticsChartStore = chartStore,
    exerciseStore = exerciseStore,
    preferencesStore = prefsStore,
    dispatchers = dispatcherProvider,
    savedStateHandle = savedStateHandle,
  )

  private fun createExerciseStore(): FakeExerciseStore {
    val fam = SyntheticFixtures.exerciseFamily()
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion()
    return FakeExerciseStore(
      initialExercises = listOf(ex),
      initialVersions = listOf(ver),
      initialFamilies = listOf(fam),
    )
  }

  @Test
  fun scopeMetricValidation_blocksInvalidPairsAndRequiresTitle() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observe = FakeObserveDataLabUseCase()
    val vm = createViewModel(
      observeDataLab = observe,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    // Select EST_1RM while scope is still ATHLETE -> incompatible!
    vm.onEvent(CustomChartBuilderUiEvent.TitleChanged("Bench 1RM"))
    vm.onEvent(CustomChartBuilderUiEvent.MetricSelected(SeriesSlot.PRIMARY, ChartMetric.EST_1RM))
    val invalid1 = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertNotNull(invalid1.primarySeries.validationError)
    assertFalse(invalid1.canSave)

    // Attempt save -> blocked
    vm.onEvent(CustomChartBuilderUiEvent.SaveClicked)
    advanceUntilIdle()
    assertTrue(observe.recordedActions.none { it.startsWith("saveCustomChart") })

    // Select MSI with EXERCISE -> incompatible!
    vm.onEvent(CustomChartBuilderUiEvent.MetricSelected(SeriesSlot.PRIMARY, ChartMetric.MSI))
    vm.onEvent(CustomChartBuilderUiEvent.ScopeTypeSelected(SeriesSlot.PRIMARY, ChartScopeType.EXERCISE))
    val invalidMsi = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertNotNull(invalidMsi.primarySeries.validationError)
    assertFalse(invalidMsi.canSave)

    // Fix to valid EST_1RM + EXERCISE + ex_press_1
    vm.onEvent(CustomChartBuilderUiEvent.MetricSelected(SeriesSlot.PRIMARY, ChartMetric.EST_1RM))
    vm.onEvent(CustomChartBuilderUiEvent.ScopeIdSelected(SeriesSlot.PRIMARY, "ex_press_1"))
    val valid = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertNull(valid.primarySeries.validationError)
    assertTrue(valid.canSave)

    // Blank title blocks save even when series valid
    vm.onEvent(CustomChartBuilderUiEvent.TitleChanged("   "))
    val blankTitle = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertNotNull(blankTitle.titleError)
    assertFalse(blankTitle.canSave)
  }

  @Test
  fun dualAxisAndMax5PinnedGuard_enforceStrictLimits() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val pinned5 = (1..5).map { idx ->
      CustomChartConfig(
        id = "p_$idx",
        title = "Pinned $idx",
        primarySeries = ChartSeriesSpec(ChartMetric.XP, ChartScopeType.ATHLETE),
        pinnedToToday = true,
        pinOrder = idx - 1,
      )
    }
    val chartStore = FakeAnalyticsChartStore(initialCharts = pinned5)
    val vm = createViewModel(
      chartStore = chartStore,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    val initial = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertFalse(initial.canPinAnother)

    // Attempting to pin a 6th chart is rejected with explicit pinLimitError
    vm.onEvent(CustomChartBuilderUiEvent.PinToTodayToggled(true))
    val afterPinAttempt = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertFalse(afterPinAttempt.pinnedToToday)
    assertNotNull(afterPinAttempt.pinLimitError)

    // Switching to Dual adds secondary series (max 2 series total)
    vm.onEvent(CustomChartBuilderUiEvent.AxisModeChanged(ChartAxisMode.DUAL))
    val dual = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(ChartAxisMode.DUAL, dual.axisMode)
    assertNotNull(dual.secondarySeries)

    vm.onEvent(CustomChartBuilderUiEvent.AxisModeChanged(ChartAxisMode.SINGLE))
    val single = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(ChartAxisMode.SINGLE, single.axisMode)
    assertNull(single.secondarySeries)
  }

  @Test
  fun previewQuery_debounces150msAndPopulatesPoints() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observe = FakeObserveDataLabUseCase()
    observe.nextPreviewChartResult = AppResult.Ok(
      ChartSeriesData(
        config = CustomChartConfig(
          id = "",
          title = "",
          primarySeries = ChartSeriesSpec(ChartMetric.VOLUME, ChartScopeType.ATHLETE),
        ),
        primaryPoints = listOf(
          ChartDataPoint(SyntheticFixtures.DEFAULT_DATE, 2400.0),
        ),
      ),
    )

    val vm = createViewModel(
      observeDataLab = observe,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )
    // Run initial load + initial preview
    advanceTimeBy(149L)
    assertTrue(observe.recordedActions.none { it.startsWith("previewCustomChart") })
    advanceTimeBy(2L)
    advanceUntilIdle()
    assertEquals(1, observe.recordedActions.count { it.startsWith("previewCustomChart") })

    // Rapid edits within 150ms coalesce into a single preview query
    vm.onEvent(CustomChartBuilderUiEvent.TimeframeSelected(ChartTimeframe.DAYS_30))
    advanceTimeBy(100L)
    vm.onEvent(CustomChartBuilderUiEvent.TimeframeSelected(ChartTimeframe.DAYS_180))
    advanceTimeBy(100L)
    assertEquals(1, observe.recordedActions.count { it.startsWith("previewCustomChart") })

    advanceTimeBy(60L)
    advanceUntilIdle()
    assertEquals(2, observe.recordedActions.count { it.startsWith("previewCustomChart") })
    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertFalse(content.preview.isEmpty)
    assertEquals(1, content.preview.primaryPointsCount)
  }

  @Test
  fun editMode_loadsExistingChartAndAllowsSaveAndDelete() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val existing = CustomChartConfig(
      id = "chart_edit_1",
      title = "Bodyweight Trend",
      primarySeries = ChartSeriesSpec(ChartMetric.BODYWEIGHT, ChartScopeType.ATHLETE),
      pinnedToToday = true,
      pinOrder = 0,
    )
    val observe = FakeObserveDataLabUseCase()
    val chartStore = FakeAnalyticsChartStore(initialCharts = listOf(existing))
    val vm = createViewModel(
      observeDataLab = observe,
      chartStore = chartStore,
      savedStateHandle = SavedStateHandle(mapOf("chartId" to "chart_edit_1")),
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    val loaded = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(loaded.isEditMode)
    assertTrue(loaded.wasOriginallyPinned)
    assertTrue(loaded.canPinAnother)

    vm.effects.test {
      vm.onEvent(CustomChartBuilderUiEvent.SaveClicked)
      advanceUntilIdle()
      assertEquals(CustomChartBuilderUiEffect.NavigateBack, awaitItem())
    }
    assertTrue("saveCustomChart(chart_edit_1)" in observe.recordedActions)

    vm.onEvent(CustomChartBuilderUiEvent.RequestDeleteClicked)
    assertTrue(vm.uiState.value.showDeleteConfirm)
    vm.effects.test {
      vm.onEvent(CustomChartBuilderUiEvent.ConfirmDeleteClicked)
      advanceUntilIdle()
      assertEquals(CustomChartBuilderUiEffect.NavigateBack, awaitItem())
    }
    assertTrue("deleteCustomChart(chart_edit_1)" in observe.recordedActions)
  }
}
