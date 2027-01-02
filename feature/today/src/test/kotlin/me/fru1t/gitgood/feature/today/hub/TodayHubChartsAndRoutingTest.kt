package me.fru1t.gitgood.feature.today.hub

import app.cash.turbine.test
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.contracts.nav.LibraryTab
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SubRegionCallerView
import me.fru1t.gitgood.core.contracts.workout.ActiveBranchSummary
import me.fru1t.gitgood.core.contracts.workout.BodyweightSummary
import me.fru1t.gitgood.core.contracts.workout.BranchCycleTemplateItem
import me.fru1t.gitgood.core.contracts.workout.ContributionDaySummary
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.PendingLootboxRef
import me.fru1t.gitgood.core.contracts.workout.PinnedChartData
import me.fru1t.gitgood.core.contracts.workout.PinnedChartPoint
import me.fru1t.gitgood.core.model.BodyweightEffSource
import me.fru1t.gitgood.core.model.ChartMetric
import me.fru1t.gitgood.core.model.ChartScopeType
import me.fru1t.gitgood.core.model.ChartSeriesSpec
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.UserPreferences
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
class TodayHubChartsAndRoutingTest {

  @Test
  fun bannersMusclesBodyweightAndContribDay_routeCorrectly() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val commit1 = SyntheticFixtures.commitAggregate(commitId = "c_single", localDate = LocalDate.of(2026, 1, 14))
    val commitStore = FakeCommitStore(initialCommits = listOf(commit1))
    val injuryWindow = SyntheticFixtures.recoveryWindow(
      id = "inj_14d",
      type = RecoveryWindowType.INJURY,
      targetMuscleIds = setOf(MajorMuscleGroup.SHOULDERS),
    )
    val snapshot = FakeObserveTodayHubUseCase.defaultSnapshot().copy(
      pendingLootboxes = listOf(
        PendingLootboxRef(
          commitId = "c_lb",
          segmentId = "seg_lb",
          localDate = SyntheticFixtures.DEFAULT_DATE,
          originType = OriginType.TEMPLATE,
          xpDeltaTotal = 180,
        ),
      ),
      activeBranchSummary = ActiveBranchSummary(
        branchId = "b_1",
        name = "Upper/Lower",
        cycleId = "cyc_1",
        sequenceIntact = true,
        templates = listOf(
          BranchCycleTemplateItem("tpl_1", "Upper A", CycleTemplateStatus.PENDING),
        ),
        nextExpected = BranchCycleTemplateItem("tpl_1", "Upper A", CycleTemplateStatus.PENDING),
      ),
      pendingInjuryCheckins = listOf(injuryWindow),
      bodyweightSummary = BodyweightSummary(
        bwEffKg = 80.0,
        bwEffSource = BodyweightEffSource.TRAILING_7D_AVERAGE,
        trailing7dSampleCount = 4,
      ),
      contributionDays = listOf(
        ContributionDaySummary(
          localDate = LocalDate.of(2026, 1, 14),
          commitCount = 1,
          dailySystemicLoad = 12.0,
          dailyXpAwarded = 150,
        ),
        ContributionDaySummary(
          localDate = LocalDate.of(2026, 1, 15),
          commitCount = 2,
          dailySystemicLoad = 20.0,
          dailyXpAwarded = 240,
        ),
      ),
      unviewedRewindSeasonId = SeasonId("2025-Q4"),
      hasArchivedRewinds = true,
    )
    val character = FakeObserveCharacterUseCase()
    val startDraft = FakeStartDraftUseCase()
    val vm = TodayHubViewModel(
      runLazyCatchUpUseCase = FakeRunLazyCatchUpUseCase(),
      observeTodayHubUseCase = FakeObserveTodayHubUseCase(snapshot),
      startDraftUseCase = startDraft,
      observeDataLabUseCase = FakeObserveDataLabUseCase(),
      observeCharacterUseCase = character,
      preferencesStore = FakePreferencesStore(UserPreferences(unitSystem = UnitSystem.METRIC)),
      commitStore = commitStore,
      timerServiceController = FakeTimerServiceController(),
      clockProvider = FakeClockProvider(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      val success = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals("80 kg", success.bodyweightCard.formattedBwEff)
      assertEquals("7-day avg (4 readings)", success.bodyweightCard.sourceLabel)

      vm.onEvent(TodayHubUiEvent.PendingLootboxClicked)
      assertEquals(
        TodayHubUiEffect.Navigate(
          NavRoute.Debrief("c_lb", "seg_lb", DebriefLaunchMode.PENDING_LOOTBOX),
        ),
        awaitItem(),
      )

      vm.onEvent(TodayHubUiEvent.InjuryCheckinClicked("inj_14d"))
      assertEquals(
        TodayHubUiEffect.Navigate(NavRoute.RecoveryWindowManager(focusCheckinWindowId = "inj_14d")),
        awaitItem(),
      )

      vm.onEvent(TodayHubUiEvent.MuscleNodeClicked(MajorMuscleGroup.CHEST))
      assertEquals(
        TodayHubUiEffect.Navigate(
          NavRoute.SubRegionOverlay(MajorMuscleGroup.CHEST, SubRegionCallerView.TODAY_HUB),
        ),
        awaitItem(),
      )

      vm.onEvent(TodayHubUiEvent.ActiveBranchCardClicked)
      assertEquals(
        TodayHubUiEffect.Navigate(NavRoute.Library(LibraryTab.ROTATIONS)),
        awaitItem(),
      )

      vm.onEvent(TodayHubUiEvent.NextExpectedQuickLaunchClicked("tpl_1"))
      assertEquals(
        TodayHubUiEffect.Navigate(NavRoute.ActiveWorkout, wormholeKind = WormholeTransitionKind.START_WORKOUT),
        awaitItem(),
      )
      assertEquals(
        listOf(LaunchSource.FromTemplate(templateId = "tpl_1", branchId = "b_1") to EffortLevelSpec.DEFAULT),
        startDraft.recordedStarts,
      )

      vm.onEvent(TodayHubUiEvent.BodyweightCardClicked)
      assertEquals(
        TodayHubUiEffect.Navigate(
          NavRoute.QuickBodyweightModal(editRecordId = null, callerContext = BodyweightCallerContext.TODAY_HUB),
        ),
        awaitItem(),
      )

      vm.onEvent(TodayHubUiEvent.QuarterlyRolloverClicked)
      assertEquals(
        TodayHubUiEffect.Navigate(NavRoute.QuarterlyRewind(seasonId = "2025-Q4")),
        awaitItem(),
      )

      vm.onEvent(TodayHubUiEvent.ContributionDayClicked(success.contributionDays[0]))
      advanceUntilIdle()
      assertEquals(
        TodayHubUiEffect.Navigate(NavRoute.CommitDetail(commitId = "c_single")),
        awaitItem(),
      )

      vm.onEvent(TodayHubUiEvent.ContributionDayClicked(success.contributionDays[1]))
      assertEquals(
        TodayHubUiEffect.Navigate(NavRoute.WorkoutHistory(filterLocalDate = "2026-01-15")),
        awaitItem(),
      )

      vm.onEvent(TodayHubUiEvent.DismissQuarterlyRollover(SeasonId("2025-Q4")))
      advanceUntilIdle()
      assertEquals(listOf(SeasonId("2025-Q4")), character.viewedRewindSeasonIds)
    }
  }

  @Test
  fun pinnedChartOverflow_unpinsAndReorders() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val chartA = PinnedChartData(
      config = CustomChartConfig(
        id = "chart_a",
        title = "Bench 1RM",
        primarySeries = ChartSeriesSpec(ChartMetric.EST_1RM, ChartScopeType.EXERCISE, "ex_1"),
        pinnedToToday = true,
        pinOrder = 0,
      ),
      primaryPoints = listOf(PinnedChartPoint("Jan 10", 1000L, 100.0)),
    )
    val chartB = PinnedChartData(
      config = CustomChartConfig(
        id = "chart_b",
        title = "Chest Capacity",
        primarySeries = ChartSeriesSpec(ChartMetric.CAPACITY, ChartScopeType.MUSCLE, "CHEST"),
        pinnedToToday = true,
        pinOrder = 1,
      ),
      primaryPoints = listOf(PinnedChartPoint("Jan 10", 1000L, 42.0)),
    )
    val dataLab = FakeObserveDataLabUseCase()
    val snapshot = FakeObserveTodayHubUseCase.defaultSnapshot().copy(
      pinnedCharts = listOf(chartA, chartB),
    )
    val vm = TodayHubViewModel(
      runLazyCatchUpUseCase = FakeRunLazyCatchUpUseCase(),
      observeTodayHubUseCase = FakeObserveTodayHubUseCase(snapshot),
      startDraftUseCase = FakeStartDraftUseCase(),
      observeDataLabUseCase = dataLab,
      observeCharacterUseCase = FakeObserveCharacterUseCase(),
      preferencesStore = FakePreferencesStore(),
      commitStore = FakeCommitStore(),
      timerServiceController = FakeTimerServiceController(),
      clockProvider = FakeClockProvider(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    vm.onEvent(TodayHubUiEvent.PinnedChartMoveDownClicked("chart_a"))
    advanceUntilIdle()
    assertTrue(dataLab.recordedActions.contains("reorderPinnedCharts([chart_b, chart_a])"))

    vm.onEvent(TodayHubUiEvent.PinnedChartMoveUpClicked("chart_b"))
    advanceUntilIdle()
    assertTrue(dataLab.recordedActions.contains("reorderPinnedCharts([chart_b, chart_a])"))

    vm.onEvent(TodayHubUiEvent.PinnedChartUnpinClicked("chart_a"))
    advanceUntilIdle()
    assertTrue(dataLab.recordedActions.contains("setChartPinned(chart_a, false)"))
  }
}
