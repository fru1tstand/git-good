package me.fru1t.gitgood.feature.history.feed

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.history.CommitSummaryRow
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeBranchTemplateStore
import me.fru1t.gitgood.core.testing.store.FakeCommitStore
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakeLedgerStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.store.FakeRecoveryStore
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
    templateNameResolver: (String) -> String? = { null },
    exercisePrimaryMuscleResolver: (String) -> MajorMuscleGroup? = { null },
  ): Pair<WorkoutHistoryViewModel, FakeRunLazyCatchUpUseCase> {
    val catchUp = FakeRunLazyCatchUpUseCase()
    val vm = WorkoutHistoryViewModel(
      commitStore = FakeCommitStore(
        initialCommits = commits,
        templateNameResolver = templateNameResolver,
        exercisePrimaryMuscleResolver = exercisePrimaryMuscleResolver,
      ),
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
  fun normalMode_tappingCommitAndRewindEventsEmitExpectedNavRoutes() = runTest {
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
      vm.onEvent(WorkoutHistoryUiEvent.PastRewindsClicked)
      assertEquals(WorkoutHistoryUiEffect.Navigate(NavRoute.QuarterlyRewind()), awaitItem())
      vm.onEvent(WorkoutHistoryUiEvent.GraphSeasonClicked("2026-Q4"))
      assertEquals(
        WorkoutHistoryUiEffect.Navigate(NavRoute.QuarterlyRewind(seasonId = "2026-Q4")),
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
  fun searchDebounce_calendarMultiCommitPicker_andFilterByDateSwitchesToFeed() = runTest {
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
    val janCells = calContent.calendarMonths
      .first { it.yearMonth == YearMonth.of(2026, 1) }
      .weeks
      .flatten()
      .filterNotNull()
    val cell = janCells.first { it.date == d1 }
    assertEquals(2, cell.commitCount)

    vm.onEvent(WorkoutHistoryUiEvent.CalendarDayClicked(d1))
    advanceUntilIdle()
    val withPicker = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(2, withPicker.dayPicker?.commits?.size)

    vm.onEvent(WorkoutHistoryUiEvent.FilterByDate(d1))
    advanceUntilIdle()
    assertEquals(HistoryViewMode.FEED, vm.uiState.value.viewMode)
  }

  @Test
  fun calendarAndGraph_spanEarliestCommitMonthDescWithWorkingSetCounts() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val novCommit = SyntheticFixtures.commitAggregate(
      commitId = "c_nov",
      localDate = LocalDate.of(2025, 11, 5),
      setCount = 3,
    ).let { agg ->
      val ex = agg.segments.first().sections.first().exercises.first()
      val updatedSets = ex.sets.mapIndexed { idx, s ->
        if (idx == 0) s.copy(attributes = SetAttributes(warmup = true)) else s
      }
      agg.copy(
        segments = listOf(
          agg.segments.first().copy(
            sections = listOf(
              agg.segments.first().sections.first().copy(
                exercises = listOf(ex.copy(sets = updatedSets)),
              ),
            ),
          ),
        ),
      )
    }

    val (vm, _) = createViewModel(commits = listOf(novCommit), dispatcher = dispatcher)
    vm.onEvent(WorkoutHistoryUiEvent.SelectViewMode(HistoryViewMode.CALENDAR))
    advanceUntilIdle()

    val calContent = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(
      listOf(YearMonth.of(2026, 1), YearMonth.of(2025, 12), YearMonth.of(2025, 11)),
      calContent.calendarMonths.map { it.yearMonth },
    )
    val novMonth = calContent.calendarMonths.last()
    assertTrue(novMonth.weeks.first().first() == null)
    val novDay5 = novMonth.weeks.flatten().filterNotNull().first { it.date == LocalDate.of(2025, 11, 5) }
    assertEquals(3, novDay5.completedSetsCount)
    assertEquals(2, novDay5.workingSetsCount)

    vm.onEvent(WorkoutHistoryUiEvent.SelectViewMode(HistoryViewMode.GRAPH))
    advanceUntilIdle()
    val graphContent = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(graphContent.contributionDays.any { it.localDate == LocalDate.of(2025, 11, 5) && it.commitCount == 1 })
  }

  @Test
  fun toCommitRowUi_formatsTitlePrioritySubtitleAndMuscleChips() {
    val withTemplate = CommitSummaryRow(
      commitId = "c_tpl",
      localDate = LocalDate.of(2027, 1, 1),
      createdAtUtc = 0L,
      utcOffsetMinutes = 0,
      ianaZoneId = "UTC",
      segmentCount = 2,
      originSummary = "TEMPLATE + RETRO",
      branchName = "3-Day Maintenance",
      completedSetsCount = 25,
      totalXpAwarded = 1110,
      prCount = 1,
      templateName = "Upper A",
      aiPrompt = "Prompt should lose",
      workingSetsByMuscle = mapOf(
        MajorMuscleGroup.TRICEPS to 6,
        MajorMuscleGroup.CHEST to 10,
        MajorMuscleGroup.BACK to 6,
      ),
      prMuscles = setOf(MajorMuscleGroup.CHEST),
    )
    val ui = WorkoutHistoryUiMapper.toCommitRowUi(withTemplate)
    assertEquals("Upper A", ui.title)
    assertEquals("Jan 1, 2027 · 3-Day Maintenance · 22 sets · 2 workouts", ui.subtitleLine)
    assertEquals("+1,110 XP", ui.xpLabel)
    assertEquals(
      listOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.BACK, MajorMuscleGroup.TRICEPS),
      ui.muscleSetCounts.map { it.muscle },
    )
    assertEquals(setOf(MajorMuscleGroup.CHEST), ui.prMuscles)

    val withFallbackMuscles = withTemplate.copy(
      commitId = "c_muscles",
      templateName = null,
      aiPrompt = null,
      totalXpAwarded = -30,
    )
    val fallbackUi = WorkoutHistoryUiMapper.toCommitRowUi(withFallbackMuscles)
    assertEquals("Chest, Back & Triceps Workout", fallbackUi.title)
    assertEquals("-30 XP", fallbackUi.xpLabel)
  }
}
