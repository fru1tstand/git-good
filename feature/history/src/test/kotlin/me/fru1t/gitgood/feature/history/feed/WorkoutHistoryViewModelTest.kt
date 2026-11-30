package me.fru1t.gitgood.feature.history.feed

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeBranchTemplateStore
import me.fru1t.gitgood.core.testing.store.FakeCommitStore
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakeLedgerStore
import me.fru1t.gitgood.core.testing.store.FakeRecoveryStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeRunLazyCatchUpUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutHistoryViewModelTest {

  private fun createViewModel(
    commits: List<me.fru1t.gitgood.core.contracts.history.CommitAggregate> = emptyList(),
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
    clock: FakeClockProvider = FakeClockProvider(),
    dispatcher: TestDispatcher,
  ): Pair<WorkoutHistoryViewModel, FakeRunLazyCatchUpUseCase> {
    val catchUp = FakeRunLazyCatchUpUseCase()
    val vm = WorkoutHistoryViewModel(
      commitStore = FakeCommitStore(initialCommits = commits),
      branchTemplateStore = FakeBranchTemplateStore(
        initialBranches = listOf(
          SyntheticFixtures.branchWithTemplates().let { it.branch to it.templates.map { t -> t.template.id } },
        ),
      ),
      exerciseStore = FakeExerciseStore(),
      recoveryStore = FakeRecoveryStore(),
      ledgerStore = FakeLedgerStore(),
      preferencesStore = FakePreferencesStore(),
      runLazyCatchUpUseCase = catchUp,
      clockProvider = clock,
      dispatchers = FakeDispatcherProvider(dispatcher),
      savedStateHandle = savedStateHandle,
    )
    return vm to catchUp
  }

  @Test
  fun pickerMode_tappingCommitEmitsReturnPickedCommitIdInsteadOfDetailNav() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val c1 = SyntheticFixtures.commitAggregate(commitId = "c_1", localDate = LocalDate.of(2026, 1, 14))
    val (vm, catchUp) = createViewModel(
      commits = listOf(c1),
      savedStateHandle = SavedStateHandle(mapOf("pickerMode" to true)),
      dispatcher = dispatcher,
    )
    advanceUntilIdle()
    assertEquals(1, catchUp.callCount)

    vm.effects.test {
      vm.onEvent(WorkoutHistoryUiEvent.CommitClicked("c_1"))
      assertEquals(WorkoutHistoryUiEffect.ReturnPickedCommitId("c_1"), awaitItem())
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun normalMode_tappingCommitNavigatesToCommitDetail() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val c1 = SyntheticFixtures.commitAggregate(commitId = "c_1", localDate = LocalDate.of(2026, 1, 14))
    val (vm, _) = createViewModel(commits = listOf(c1), dispatcher = dispatcher)
    advanceUntilIdle()

    vm.effects.test {
      vm.onEvent(WorkoutHistoryUiEvent.CommitClicked("c_1"))
      assertEquals(
        WorkoutHistoryUiEffect.Navigate(NavRoute.CommitDetail("c_1", startInAmendMode = false)),
        awaitItem(),
      )
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun filterLocalDate_prefiltersCommitsAndClearDateFilterRestoresAll() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val targetDate = LocalDate.of(2026, 1, 10)
    val otherDate = LocalDate.of(2026, 1, 12)
    val cTarget = SyntheticFixtures.commitAggregate(commitId = "c_target", localDate = targetDate)
    val cOther = SyntheticFixtures.commitAggregate(commitId = "c_other", localDate = otherDate)

    val (vm, _) = createViewModel(
      commits = listOf(cTarget, cOther),
      savedStateHandle = SavedStateHandle(mapOf("filterLocalDate" to targetDate.toString())),
      dispatcher = dispatcher,
    )
    advanceUntilIdle()

    val filtered = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(listOf("c_target"), filtered.commits.map { it.commitId })
    assertEquals(targetDate, filtered.filter.fromLocalDate)

    vm.onEvent(WorkoutHistoryUiEvent.ClearDateFilter)
    advanceUntilIdle()

    val all = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(listOf("c_other", "c_target"), all.commits.map { it.commitId })
    assertNull(all.filter.fromLocalDate)
  }

  @Test
  fun keysetPagination_loads30PerPageAndAppendsNextPage() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val baseDate = LocalDate.of(2026, 1, 15)
    val commits = (1..35).map { idx ->
      SyntheticFixtures.commitAggregate(
        commitId = "c_%02d".format(idx),
        localDate = baseDate.minusDays(idx.toLong()),
        createdAtUtc = SyntheticFixtures.DEFAULT_UTC_MILLIS - idx * 1_000L,
      )
    }

    val (vm, _) = createViewModel(commits = commits, dispatcher = dispatcher)
    advanceUntilIdle()

    val page1 = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(30, page1.commits.size)
    assertTrue(page1.hasMore)

    vm.onEvent(WorkoutHistoryUiEvent.LoadMore)
    advanceUntilIdle()

    val page2 = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(35, page2.commits.size)
    assertFalse(page2.hasMore)
  }

  @Test
  fun searchDebounce_andCalendarMultiCommitDayPickerWork() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val d1 = LocalDate.of(2026, 1, 11)
    val c1 = SyntheticFixtures.commitAggregate(
      commitId = "c_tpl",
      localDate = d1,
      originType = OriginType.TEMPLATE,
      utcOffsetMinutes = 0,
      ianaZoneId = "UTC",
    )
    val c2 = SyntheticFixtures.commitAggregate(
      commitId = "c_retro",
      localDate = d1,
      originType = OriginType.RETRO,
      utcOffsetMinutes = -480,
      ianaZoneId = "America/Los_Angeles",
    )

    val (vm, _) = createViewModel(commits = listOf(c1, c2), dispatcher = dispatcher)
    advanceUntilIdle()

    vm.onEvent(WorkoutHistoryUiEvent.SearchQueryChanged("RETRO"))
    advanceTimeBy(150)
    advanceUntilIdle()

    val searched = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(listOf("c_retro"), searched.commits.map { it.commitId })

    vm.onEvent(WorkoutHistoryUiEvent.ClearAllFilters)
    vm.onEvent(WorkoutHistoryUiEvent.SelectViewMode(HistoryViewMode.CALENDAR))
    advanceUntilIdle()

    val calContent = (vm.uiState.value.loadState as UiLoadState.Success).data
    val cell = calContent.calendarCells.first { it.date == d1 }
    assertEquals(2, cell.commitCount)

    vm.onEvent(WorkoutHistoryUiEvent.CalendarDayClicked(cell))
    advanceUntilIdle()
    val withPicker = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(2, withPicker.dayPicker?.commits?.size)
  }
}
