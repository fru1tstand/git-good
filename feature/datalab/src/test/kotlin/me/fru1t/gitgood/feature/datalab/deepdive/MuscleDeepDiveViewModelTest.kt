package me.fru1t.gitgood.feature.datalab.deepdive

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.datalab.CalibrationInspectorState
import me.fru1t.gitgood.core.contracts.datalab.DecayCurveData
import me.fru1t.gitgood.core.contracts.datalab.ExerciseCalibrationInspectorRow
import me.fru1t.gitgood.core.contracts.datalab.HeroChartSeries
import me.fru1t.gitgood.core.contracts.datalab.MuscleDeepDiveState
import me.fru1t.gitgood.core.contracts.datalab.ObserveDataLabUseCase
import me.fru1t.gitgood.core.contracts.datalab.PerExerciseAnalytics
import me.fru1t.gitgood.core.contracts.datalab.ReferenceContender
import me.fru1t.gitgood.core.contracts.datalab.SubRegionBalanceView
import me.fru1t.gitgood.core.contracts.datalab.SubRegionRow
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeBodyweightStore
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
class MuscleDeepDiveViewModelTest {

  private fun createViewModel(
    observeDataLab: ObserveDataLabUseCase = FakeObserveDataLabUseCase(initialDeepDive = sampleDeepDive()),
    bodyweightStore: FakeBodyweightStore = FakeBodyweightStore(),
    exerciseStore: FakeExerciseStore = createExerciseStore(),
    prefsStore: FakePreferencesStore = FakePreferencesStore(),
    savedStateHandle: SavedStateHandle = SavedStateHandle(mapOf("muscleId" to "CHEST")),
    dispatcherProvider: FakeDispatcherProvider = FakeDispatcherProvider(StandardTestDispatcher()),
  ): MuscleDeepDiveViewModel = MuscleDeepDiveViewModel(
    observeDataLabUseCase = observeDataLab,
    bodyweightStore = bodyweightStore,
    exerciseStore = exerciseStore,
    preferencesStore = prefsStore,
    dispatchers = dispatcherProvider,
    savedStateHandle = savedStateHandle,
  )

  private fun createExerciseStore(): FakeExerciseStore {
    val fam = SyntheticFixtures.exerciseFamily()
    val (ex1, ver1) = SyntheticFixtures.exerciseWithVersion(id = "ex_press_1", canonicalName = "Synthetic Bench Press")
    val (ex2, ver2) = SyntheticFixtures.exerciseWithVersion(id = "ex_incline_1", canonicalName = "Synthetic Incline Press")
    return FakeExerciseStore(
      initialExercises = listOf(ex1, ex2),
      initialVersions = listOf(ver1, ver2),
      initialFamilies = listOf(fam),
    )
  }

  @Test
  fun initialExerciseId_preselectsPerExerciseSubTabAndLoadsDetail() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion(id = "ex_incline_1", canonicalName = "Synthetic Incline Press")
    val observe = FakeObserveDataLabUseCase(
      initialDeepDive = sampleDeepDive(),
      initialPerExercise = PerExerciseAnalytics(exercise = ex, activeVersion = ver),
    )
    val vm = createViewModel(
      observeDataLab = observe,
      savedStateHandle = SavedStateHandle(mapOf("muscleId" to "CHEST", "initialExerciseId" to "ex_incline_1")),
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(DeepDiveTab.PER_EXERCISE, content.activeTab)
    assertEquals("ex_incline_1", content.selectedExerciseId)
    assertEquals("Synthetic Incline Press", content.perExerciseDetail?.canonicalName)
    assertTrue("observePerExerciseDetail(ex_incline_1, null)" in observe.recordedActions)
  }

  @Test
  fun overlayBodyweight_withoutRecordsNavigatesToView4AndEnablesAfterResult() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val bwStore = FakeBodyweightStore()
    val observe = FakeObserveDataLabUseCase(initialDeepDive = sampleDeepDive(hasBw = false))
    val savedStateHandle = SavedStateHandle(mapOf("muscleId" to "CHEST"))
    val vm = createViewModel(
      observeDataLab = observe,
      bodyweightStore = bwStore,
      savedStateHandle = savedStateHandle,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.effects.test {
      vm.onEvent(MuscleDeepDiveUiEvent.ToggleOverlayBodyweight)
      assertEquals(
        MuscleDeepDiveUiEffect.Navigate(NavRoute.QuickBodyweightModal(callerContext = BodyweightCallerContext.DATA_LAB)),
        awaitItem(),
      )
    }

    bwStore.upsertRecord(SyntheticFixtures.bodyweightRecord())
    savedStateHandle[NavResultKeys.RESULT_BODYWEIGHT_SAVED] = true
    advanceUntilIdle()

    val updated = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(updated.heroSeries.hasBodyweightRecords)
    assertTrue(updated.heroSeries.overlayBodyweight)
  }

  @Test
  fun subRegionTargetEditor_enforces100PercentSumGuardAndResetsToDefaults() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observe = FakeObserveDataLabUseCase(initialDeepDive = sampleDeepDive())
    val vm = createViewModel(
      observeDataLab = observe,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(MuscleDeepDiveUiEvent.OpenSubRegionEditor)
    advanceUntilIdle()
    val opened = (vm.uiState.value.loadState as UiLoadState.Success).data.subRegion.editor!!
    assertTrue(opened.canSave)
    assertNull(opened.sumError)

    // Modify MID_CHEST from 45 -> 60 (total becomes 115%)
    vm.onEvent(MuscleDeepDiveUiEvent.UpdateSubRegionPct(MuscleSubRegion.MID_CHEST, "60"))
    advanceUntilIdle()
    val invalid = (vm.uiState.value.loadState as UiLoadState.Success).data.subRegion.editor!!
    assertFalse(invalid.canSave)
    assertNotNull(invalid.sumError)

    // Attempt save while != 100% -> blocked
    vm.onEvent(MuscleDeepDiveUiEvent.SaveSubRegionTargets)
    advanceUntilIdle()
    assertTrue(observe.recordedActions.none { it.startsWith("updateSubRegionTargets") })

    // Reset to Defaults -> restores 100% defaults and persists
    vm.onEvent(MuscleDeepDiveUiEvent.ResetSubRegionTargetsToDefaults)
    advanceUntilIdle()
    val reset = (vm.uiState.value.loadState as UiLoadState.Success).data.subRegion.editor!!
    assertTrue(reset.canSave)
    assertNull(reset.sumError)
    assertEquals(100.0, reset.totalPct, 0.01)
    assertTrue("updateSubRegionTargets(CHEST)" in observe.recordedActions)
  }

  @Test
  fun manualReferenceOverride_setsAndClearsViaUseCase() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observe = FakeObserveDataLabUseCase(initialDeepDive = sampleDeepDive())
    val vm = createViewModel(
      observeDataLab = observe,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(MuscleDeepDiveUiEvent.SetManualReferenceOverride("ex_incline_1"))
    advanceUntilIdle()
    assertTrue("setManualReferenceOverride(CHEST, MASS_KG, ex_incline_1)" in observe.recordedActions)

    vm.onEvent(MuscleDeepDiveUiEvent.ClearManualReferenceOverride)
    advanceUntilIdle()
    assertTrue("setManualReferenceOverride(CHEST, MASS_KG, null)" in observe.recordedActions)
  }

  @Test
  fun muscleSwitcherHeroControlsAndSearchDebounce_updateState() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observe = FakeObserveDataLabUseCase(initialDeepDive = sampleDeepDive())
    val vm = createViewModel(
      observeDataLab = observe,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(MuscleDeepDiveUiEvent.SelectMuscle(MajorMuscleGroup.LEGS))
    vm.onEvent(MuscleDeepDiveUiEvent.SelectTimeframe(ChartTimeframe.YEAR_1))
    vm.onEvent(MuscleDeepDiveUiEvent.ToggleNormalized)
    vm.onEvent(MuscleDeepDiveUiEvent.SelectSubRegionWindow(SubRegionWindow.SEASON))
    advanceUntilIdle()
    assertTrue(
      "observeMuscleDeepDive(LEGS, SEASON, false, YEAR_1)" in observe.recordedActions,
    )

    // Search debounce (100ms)
    vm.onEvent(MuscleDeepDiveUiEvent.ExerciseSearchQueryChanged("Incline"))
    advanceTimeBy(50L)
    val beforeDebounce = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(2, beforeDebounce.filteredExercises.size)

    advanceTimeBy(60L)
    advanceUntilIdle()
    val afterDebounce = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(1, afterDebounce.filteredExercises.size)
    assertEquals("ex_incline_1", afterDebounce.filteredExercises.first().exerciseId)
  }

  @Test
  fun observeError_rendersErrorAndRecoversOnRetry() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    var shouldThrow = true
    val delegate = FakeObserveDataLabUseCase(initialDeepDive = sampleDeepDive())
    val flaky = object : ObserveDataLabUseCase by delegate {
      override fun observeMuscleDeepDive(
        muscleId: MajorMuscleGroup,
        window: SubRegionWindow,
        normalized: Boolean,
        timeframe: ChartTimeframe,
      ): Flow<MuscleDeepDiveState> = flow {
        if (shouldThrow) throw IllegalStateException("Deep dive load failure")
        emit(sampleDeepDive())
      }
    }
    val vm = createViewModel(
      observeDataLab = flaky,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    assertTrue(vm.uiState.value.loadState is UiLoadState.Error)

    shouldThrow = false
    vm.onEvent(MuscleDeepDiveUiEvent.RetryObserve)
    advanceUntilIdle()
    assertTrue(vm.uiState.value.loadState is UiLoadState.Success)
  }

  private fun sampleDeepDive(hasBw: Boolean = false): MuscleDeepDiveState = MuscleDeepDiveState(
    muscleId = MajorMuscleGroup.CHEST,
    capacity42d = 10.5,
    acute7d = 8.0,
    freshness = 0.85,
    neglectRatio = 0.76,
    neglectState = NeglectState.NONE,
    coldStartSessionsCount = 3,
    isColdStart = true,
    populationFloorRatio = 0.92,
    heroSeries = HeroChartSeries(timeframe = ChartTimeframe.DAYS_90, isNormalized = true),
    decayCurve = DecayCurveData(referenceExerciseId = "ex_press_1", referenceExerciseName = "Synthetic Bench Press"),
    subRegionBalance = SubRegionBalanceView(
      muscleId = MajorMuscleGroup.CHEST,
      window = SubRegionWindow.DAYS_42,
      rows = listOf(
        SubRegionRow(MuscleSubRegion.MID_CHEST, 0.45, 0.50, 0.05),
        SubRegionRow(MuscleSubRegion.UPPER_CHEST, 0.40, 0.35, -0.05),
        SubRegionRow(MuscleSubRegion.LOWER_CHEST, 0.15, 0.15, 0.0),
      ),
      l1Error = 0.10,
    ),
    top3ReferenceContenders = listOf(
      ReferenceContender(
        MajorMuscleGroup.CHEST, AnchorUnitClass.MASS_KG, "ex_press_1",
        "Synthetic Bench Press", 6, 18, true, false, 0,
      ),
    ),
    calibrationInspector = CalibrationInspectorState(
      muscleId = MajorMuscleGroup.CHEST,
      anchorUnitClass = AnchorUnitClass.MASS_KG,
      msi = 100.0,
      currentReferenceExerciseId = "ex_press_1",
      currentReferenceExerciseName = "Synthetic Bench Press",
      isManualOverride = false,
      exerciseParams = listOf(
        ExerciseCalibrationInspectorRow("ex_press_1", "Synthetic Bench Press", "", 1.0, 0.21, 6, 0.05),
      ),
    ),
    hasBodyweightRecords = hasBw,
  )
}
