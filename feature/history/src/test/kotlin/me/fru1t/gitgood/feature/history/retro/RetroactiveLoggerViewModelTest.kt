package me.fru1t.gitgood.feature.history.retro

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.debrief.FinalizedReceipt
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeBranchTemplateStore
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeLogRetroWorkoutUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RetroactiveLoggerViewModelTest {

  private fun createHarness(
    initialLocalDate: String? = null,
    retroUseCase: FakeLogRetroWorkoutUseCase = FakeLogRetroWorkoutUseCase(),
    clock: FakeClockProvider = FakeClockProvider(),
    dispatcher: TestDispatcher,
  ): Pair<RetroactiveLoggerViewModel, SavedStateHandle> {
    val (ex1, ver1) = SyntheticFixtures.exerciseWithVersion(id = "ex_press_1", canonicalName = "Synthetic Bench")
    val fam = SyntheticFixtures.exerciseFamily()
    val tpl = SyntheticFixtures.workoutTemplate(id = "tpl_upper_1", name = "Synthetic Upper A")
    val savedStateHandle = if (initialLocalDate != null) {
      SavedStateHandle(mapOf("initialLocalDate" to initialLocalDate))
    } else {
      SavedStateHandle()
    }
    val vm = RetroactiveLoggerViewModel(
      logRetroWorkoutUseCase = retroUseCase,
      exerciseStore = FakeExerciseStore(
        initialExercises = listOf(ex1),
        initialVersions = listOf(ver1),
        initialFamilies = listOf(fam),
      ),
      branchTemplateStore = FakeBranchTemplateStore(initialTemplates = listOf(tpl)),
      preferencesStore = FakePreferencesStore(),
      clockProvider = clock,
      dispatchers = FakeDispatcherProvider(dispatcher),
      savedStateHandle = savedStateHandle,
    )
    return vm to savedStateHandle
  }

  @Test
  fun futureDate_isStrictlyBlockedAndNeverInvokesUseCase() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val retroUseCase = FakeLogRetroWorkoutUseCase()
    val clock = FakeClockProvider() // 2026-01-15
    val (vm, savedStateHandle) = createHarness(retroUseCase = retroUseCase, clock = clock, dispatcher = dispatcher)
    advanceUntilIdle()

    savedStateHandle[NavResultKeys.RESULT_SELECTED_EXERCISE_ID] = "ex_press_1"
    advanceUntilIdle()

    vm.onEvent(RetroactiveLoggerUiEvent.DateTextChanged("2026-01-16"))
    advanceUntilIdle()

    val futureState = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(futureState.isFutureDate)
    assertFalse(futureState.canSave)
    assertTrue(futureState.dateValidationError?.contains("Future dates") == true)

    vm.onEvent(RetroactiveLoggerUiEvent.SaveClicked)
    advanceUntilIdle()
    assertTrue(retroUseCase.recordedDrafts.isEmpty())
  }

  @Test
  fun closedSeasonSave_displaysBadgeAndRoutesToCommitDetail() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val pastClosedDate = LocalDate.of(2025, 11, 20)
    val retroUseCase = FakeLogRetroWorkoutUseCase(
      nextResult = AppResult.Ok(
        FinalizedReceipt(
          commitId = "retro_closed_1",
          segmentId = "retro_closed_1_seg_0",
          localDate = pastClosedDate,
          seasonId = SeasonId.fromLocalDate(pastClosedDate),
          isClosedSeason = true,
        ),
      ),
    )
    val (vm, savedStateHandle) = createHarness(
      initialLocalDate = pastClosedDate.toString(),
      retroUseCase = retroUseCase,
      dispatcher = dispatcher,
    )
    advanceUntilIdle()

    val initial = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(initial.isClosedSeason)

    vm.effects.test {
      vm.onEvent(RetroactiveLoggerUiEvent.AddExerciseClicked)
      assertEquals(
        RetroactiveLoggerUiEffect.Navigate(NavRoute.ExerciseSelector(ExerciseSelectorMode.RETRO_LOGGER)),
        awaitItem(),
      )
      cancelAndIgnoreRemainingEvents()
    }

    savedStateHandle[NavResultKeys.RESULT_SELECTED_EXERCISE_ID] = "ex_press_1"
    advanceUntilIdle()

    vm.effects.test {
      vm.onEvent(RetroactiveLoggerUiEvent.SaveClicked)
      advanceUntilIdle()
      assertEquals(
        RetroactiveLoggerUiEffect.Navigate(
          NavRoute.CommitDetail(commitId = "retro_closed_1", startInAmendMode = false),
        ),
        awaitItem(),
      )
      cancelAndIgnoreRemainingEvents()
    }
    assertEquals(1, retroUseCase.recordedDrafts.size)
  }

  @Test
  fun currentSeasonSave_viaTemplateLoader_routesToDebriefLive() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val currentDate = LocalDate.of(2026, 1, 14)
    val retroUseCase = FakeLogRetroWorkoutUseCase(
      nextResult = AppResult.Ok(
        FinalizedReceipt(
          commitId = "retro_cur_1",
          segmentId = "retro_cur_1_seg_0",
          localDate = currentDate,
          seasonId = SeasonId.fromLocalDate(currentDate),
          isClosedSeason = false,
        ),
      ),
    )
    val (vm, _) = createHarness(
      initialLocalDate = currentDate.toString(),
      retroUseCase = retroUseCase,
      dispatcher = dispatcher,
    )
    advanceUntilIdle()

    vm.onEvent(RetroactiveLoggerUiEvent.TemplateSelected("tpl_upper_1", null))
    advanceUntilIdle()

    val loaded = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertFalse(loaded.isClosedSeason)
    assertTrue(loaded.exercises.isNotEmpty())
    assertTrue(loaded.canSave)

    vm.effects.test {
      vm.onEvent(RetroactiveLoggerUiEvent.SaveClicked)
      advanceUntilIdle()
      assertEquals(
        RetroactiveLoggerUiEffect.Navigate(
          NavRoute.Debrief(
            commitId = "retro_cur_1",
            segmentId = "retro_cur_1_seg_0",
            mode = DebriefLaunchMode.LIVE,
          ),
        ),
        awaitItem(),
      )
      cancelAndIgnoreRemainingEvents()
    }
  }
}
