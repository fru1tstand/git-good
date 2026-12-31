package me.fru1t.gitgood.feature.today.bodyweight

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.workout.BodyweightSummary
import me.fru1t.gitgood.core.contracts.workout.BodyweightWriteReceipt
import me.fru1t.gitgood.core.model.BodyweightEffSource
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeBodyweightStore
import me.fru1t.gitgood.core.testing.usecase.FakeLogBodyweightUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QuickBodyweightViewModelTest {

  private fun createViewModel(
    logBodyweight: FakeLogBodyweightUseCase = FakeLogBodyweightUseCase(),
    bodyweightStore: FakeBodyweightStore = FakeBodyweightStore(),
    clock: FakeClockProvider = FakeClockProvider(),
    editRecordId: String? = null,
    callerContext: BodyweightCallerContext = BodyweightCallerContext.TODAY_HUB,
    dispatcherProvider: FakeDispatcherProvider = FakeDispatcherProvider(StandardTestDispatcher()),
  ): QuickBodyweightViewModel = QuickBodyweightViewModel(
    logBodyweightUseCase = logBodyweight,
    bodyweightStore = bodyweightStore,
    clockProvider = clock,
    savedStateHandle = SavedStateHandle(
      buildMap {
        put("callerContext", callerContext.name)
        if (editRecordId != null) put("editRecordId", editRecordId)
      },
    ),
    dispatchers = dispatcherProvider,
  )

  @Test
  fun createMode_validatesNonPositiveAndFutureDateAndEmitsXpToastAndResultOnSave() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val clock = FakeClockProvider()
    val today = clock.currentLocalDate()
    val logBw = FakeLogBodyweightUseCase(
      initialSummary = BodyweightSummary(
        bwEffKg = 80.0,
        bwEffSource = BodyweightEffSource.TRAILING_7D_AVERAGE,
        trailing7dSampleCount = 3,
        latest = SyntheticFixtures.bodyweightRecord(rawValue = 176.4, unit = WeightUnit.LB),
        todayCheckinLogged = false,
        preferredWeightUnit = WeightUnit.LB,
      ),
    )
    val vm = createViewModel(
      logBodyweight = logBw,
      clock = clock,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      val initial = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertFalse(initial.isEditMode)
      assertEquals("7-day avg (3 readings)", initial.bwEffSourceLabel)
      assertEquals("176.4", initial.weightInput)

      // Invalid <= 0
      vm.onEvent(QuickBodyweightUiEvent.WeightInputChanged("0"))
      vm.onEvent(QuickBodyweightUiEvent.SaveClicked)
      val errZero = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertNotNull(errZero.weightError)
      assertTrue(logBw.recordedSaves.isEmpty())

      // Future date
      vm.onEvent(QuickBodyweightUiEvent.WeightInputChanged("178.0"))
      vm.onEvent(QuickBodyweightUiEvent.DateSelected(today.plusDays(1)))
      vm.onEvent(QuickBodyweightUiEvent.SaveClicked)
      val errFuture = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertNotNull(errFuture.dateError)
      assertTrue(logBw.recordedSaves.isEmpty())

      // Valid save
      vm.onEvent(QuickBodyweightUiEvent.DateSelected(today))
      vm.onEvent(QuickBodyweightUiEvent.SaveClicked)
      advanceUntilIdle()

      assertEquals(1, logBw.recordedSaves.size)
      assertEquals(null, logBw.recordedSaves[0].recordId)
      assertEquals(178.0, logBw.recordedSaves[0].rawValue, 0.001)
      assertEquals(
        QuickBodyweightUiEffect.SaveCompleted(
          resultKey = NavResultKeys.RESULT_BODYWEIGHT_SAVED,
          recordId = "bw_1",
          awardedCheckinXp = 20,
        ),
        awaitItem(),
      )
      expectNoEvents()
    }
  }

  @Test
  fun nonTodayHubContext_emitsShowCheckinXpToastAndSaveCompletedWithXp() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val clock = FakeClockProvider()
    val logBw = FakeLogBodyweightUseCase(
      initialSummary = BodyweightSummary(
        latest = SyntheticFixtures.bodyweightRecord(rawValue = 176.4, unit = WeightUnit.LB),
        todayCheckinLogged = false,
        preferredWeightUnit = WeightUnit.LB,
      ),
    )
    val vm = createViewModel(
      logBodyweight = logBw,
      clock = clock,
      callerContext = BodyweightCallerContext.ACTIVE_WORKOUT,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      vm.onEvent(QuickBodyweightUiEvent.WeightInputChanged("178.0"))
      vm.onEvent(QuickBodyweightUiEvent.SaveClicked)
      advanceUntilIdle()

      assertEquals(QuickBodyweightUiEffect.ShowCheckinXpToast(20), awaitItem())
      assertEquals(
        QuickBodyweightUiEffect.SaveCompleted(
          resultKey = NavResultKeys.RESULT_BODYWEIGHT_SAVED,
          recordId = "bw_1",
          awardedCheckinXp = 20,
        ),
        awaitItem(),
      )
    }
  }

  @Test
  fun editMode_loadsExistingRecordAndUpdatesWithoutXpToastWhenZeroXpAwarded() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val existing = SyntheticFixtures.bodyweightRecord(
      id = "bw_edit_9",
      localDate = LocalDate.of(2026, 1, 10),
      rawValue = 82.5,
      unit = WeightUnit.KG,
    )
    val bwStore = FakeBodyweightStore(initialRecords = listOf(existing))
    val logBw = FakeLogBodyweightUseCase(
      initialSummary = BodyweightSummary(
        bwEffKg = 82.5,
        bwEffSource = BodyweightEffSource.MOST_RECENT_FALLBACK,
        trailing7dSampleCount = 1,
        latest = existing,
        preferredWeightUnit = WeightUnit.KG,
      ),
    ).apply {
      nextSaveResult = AppResult.Ok(
        BodyweightWriteReceipt(
          record = existing.copy(rawValue = 81.0),
          awardedCheckinXp = 0,
          updatedBwEffKg = 81.0,
        ),
      )
    }
    val vm = createViewModel(
      logBodyweight = logBw,
      bodyweightStore = bwStore,
      editRecordId = "bw_edit_9",
      callerContext = BodyweightCallerContext.CHARACTER_SHEET,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      val state = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertTrue(state.isEditMode)
      assertEquals("bw_edit_9", state.editRecordId)
      assertEquals("82.5", state.weightInput)
      assertEquals(WeightUnit.KG, state.selectedUnit)
      assertEquals(LocalDate.of(2026, 1, 10), state.selectedDate)
      assertEquals("Last reading", state.bwEffSourceLabel)

      vm.onEvent(QuickBodyweightUiEvent.WeightInputChanged("81.0"))
      vm.onEvent(QuickBodyweightUiEvent.SaveClicked)
      advanceUntilIdle()

      assertEquals("bw_edit_9", logBw.recordedSaves.single().recordId)
      assertEquals(81.0, logBw.recordedSaves.single().rawValue, 0.001)
      assertEquals(
        QuickBodyweightUiEffect.SaveCompleted(
          resultKey = NavResultKeys.RESULT_BODYWEIGHT_SAVED,
          recordId = "bw_edit_9",
          awardedCheckinXp = 0,
        ),
        awaitItem(),
      )
    }
  }

  @Test
  fun activeWorkoutMissingBodyweightContext_dismissesCleanly() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val vm = createViewModel(
      logBodyweight = FakeLogBodyweightUseCase(BodyweightSummary()),
      callerContext = BodyweightCallerContext.ACTIVE_WORKOUT,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      val state = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertTrue(state.callerContextNote.contains("relative-only load"))

      vm.onEvent(QuickBodyweightUiEvent.DismissClicked)
      assertEquals(
        QuickBodyweightUiEffect.Dismissed(BodyweightCallerContext.ACTIVE_WORKOUT),
        awaitItem(),
      )
    }
  }

  @Test
  fun weightSteppers_adjustByTenthAndWholeUnitWithoutFloatDrift() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val logBw = FakeLogBodyweightUseCase(
      initialSummary = BodyweightSummary(
        latest = SyntheticFixtures.bodyweightRecord(rawValue = 174.0, unit = WeightUnit.LB),
        preferredWeightUnit = WeightUnit.LB,
      ),
    )
    val vm = createViewModel(
      logBodyweight = logBw,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    vm.onEvent(QuickBodyweightUiEvent.StepWeight(0.1))
    assertEquals("174.1", (vm.uiState.value.loadState as UiLoadState.Success).data.weightInput)

    vm.onEvent(QuickBodyweightUiEvent.StepWeight(1.0))
    assertEquals("175.1", (vm.uiState.value.loadState as UiLoadState.Success).data.weightInput)

    vm.onEvent(QuickBodyweightUiEvent.StepWeight(-0.1))
    assertEquals("175.0", (vm.uiState.value.loadState as UiLoadState.Success).data.weightInput)

    vm.onEvent(QuickBodyweightUiEvent.StepWeight(-1.0))
    assertEquals("174.0", (vm.uiState.value.loadState as UiLoadState.Success).data.weightInput)
  }

  @Test
  fun stepDateBackAndForward_respectsTodayUpperBoundAndUpdatesSubtitle() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val clock = FakeClockProvider()
    val today = clock.currentLocalDate()
    val vm = createViewModel(
      clock = clock,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    val initial = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(today, initial.selectedDate)
    assertEquals("Today", initial.dateSubtitle)
    assertFalse(initial.canStepDateForward)

    vm.onEvent(QuickBodyweightUiEvent.StepDateForward)
    val afterNoOp = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(today, afterNoOp.selectedDate)
    assertNull(afterNoOp.dateError)
    assertFalse(afterNoOp.canStepDateForward)

    vm.onEvent(QuickBodyweightUiEvent.StepDateBack)
    val yesterdayState = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(today.minusDays(1), yesterdayState.selectedDate)
    assertEquals("Yesterday", yesterdayState.dateSubtitle)
    assertTrue(yesterdayState.canStepDateForward)

    vm.onEvent(QuickBodyweightUiEvent.StepDateBack)
    val twoDaysAgo = today.minusDays(2)
    val olderState = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(twoDaysAgo, olderState.selectedDate)
    assertEquals(twoDaysAgo.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()), olderState.dateSubtitle)
    assertTrue(olderState.canStepDateForward)

    vm.onEvent(QuickBodyweightUiEvent.StepDateForward)
    vm.onEvent(QuickBodyweightUiEvent.StepDateForward)
    val backToToday = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(today, backToToday.selectedDate)
    assertEquals("Today", backToToday.dateSubtitle)
    assertFalse(backToToday.canStepDateForward)
  }

  @Test
  fun unitChanged_liveUpdatesBwEffLabelAndThreeMonthTrendChart() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val clock = FakeClockProvider()
    val today = clock.currentLocalDate()
    val records = listOf(
      SyntheticFixtures.bodyweightRecord(id = "bw_1", localDate = today.minusDays(10), rawValue = 176.0, unit = WeightUnit.LB),
      SyntheticFixtures.bodyweightRecord(id = "bw_2", localDate = today.minusDays(1), rawValue = 176.4, unit = WeightUnit.LB),
    )
    val vm = createViewModel(
      logBodyweight = FakeLogBodyweightUseCase(
        initialSummary = BodyweightSummary(
          bwEffKg = 80.0,
          bwEffSource = BodyweightEffSource.MOST_RECENT_FALLBACK,
          trailing7dSampleCount = 1,
          latest = records.last(),
          preferredWeightUnit = WeightUnit.LB,
        ),
      ),
      bodyweightStore = FakeBodyweightStore(initialRecords = records),
      clock = clock,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    val lbState = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(WeightUnit.LB, lbState.selectedUnit)
    assertEquals("lb", lbState.trendChartData?.yUnitLabel)
    assertTrue(lbState.bwEffLabel?.endsWith("lb") == true)

    vm.onEvent(QuickBodyweightUiEvent.UnitChanged(WeightUnit.KG))
    val kgState = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(WeightUnit.KG, kgState.selectedUnit)
    assertEquals("80 kg", kgState.bwEffLabel)
    assertEquals("kg", kgState.trendChartData?.yUnitLabel)
  }
}
