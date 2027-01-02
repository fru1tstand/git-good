package me.fru1t.gitgood.feature.today.hub

import app.cash.turbine.test
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.ActiveBranchSummary
import me.fru1t.gitgood.core.contracts.workout.BranchCycleTemplateItem
import me.fru1t.gitgood.core.contracts.workout.DraftSummary
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.MuscleHubSummary
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.DerivedDraftState
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.RecoveryWindowType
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
import me.fru1t.gitgood.core.ui.components.MuscleSetCount
import me.fru1t.gitgood.core.ui.components.WormholeTransitionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TodayHubSplitAndBalanceTest {

  private fun createViewModel(
    observeTodayHub: FakeObserveTodayHubUseCase,
    startDraft: FakeStartDraftUseCase,
    dispatcherProvider: FakeDispatcherProvider,
  ): TodayHubViewModel = TodayHubViewModel(
    runLazyCatchUpUseCase = FakeRunLazyCatchUpUseCase(),
    observeTodayHubUseCase = observeTodayHub,
    startDraftUseCase = startDraft,
    observeDataLabUseCase = FakeObserveDataLabUseCase(),
    observeCharacterUseCase = FakeObserveCharacterUseCase(),
    preferencesStore = FakePreferencesStore(),
    commitStore = FakeCommitStore(),
    timerServiceController = FakeTimerServiceController(),
    clockProvider = FakeClockProvider(),
    dispatchers = dispatcherProvider,
  )

  @Test
  fun nextExpectedQuickLaunch_startsDraftWhenIdle_blocksWhenDraftActive_andSurfacesErr() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val startDraft = FakeStartDraftUseCase()
    val base = FakeObserveTodayHubUseCase.defaultSnapshot()
    val branch = ActiveBranchSummary(
      branchId = "br_1",
      name = "Push/Pull",
      cycleId = "cy_1",
      sequenceIntact = true,
      templates = listOf(
        BranchCycleTemplateItem(
          templateId = "tpl_1",
          name = "Push A",
          status = CycleTemplateStatus.PENDING,
          exerciseCount = 5,
          estimatedDurationMinutes = 42,
          hasMuscleSlots = true,
          muscleSetCounts = mapOf(MajorMuscleGroup.CHEST to 8, MajorMuscleGroup.TRICEPS to 4),
        ),
      ),
      nextExpected = BranchCycleTemplateItem("tpl_1", "Push A", CycleTemplateStatus.PENDING),
    )
    val hub = FakeObserveTodayHubUseCase(base.copy(activeBranchSummary = branch))
    val vm = createViewModel(hub, startDraft, FakeDispatcherProvider(dispatcher))

    vm.effects.test {
      advanceUntilIdle()
      val content = (vm.uiState.value.loadState as UiLoadState.Success).data
      val branchUi = content.activeBranch!!
      assertEquals(1, branchUi.templates.size)
      assertEquals(5, branchUi.templates.first().exerciseCount)
      assertEquals(42, branchUi.templates.first().estimatedDurationMinutes)
      assertTrue(branchUi.templates.first().hasMuscleSlots)
      assertTrue(branchUi.templates.first().isTodayExpected)
      assertEquals(
        listOf(MuscleSetCount(MajorMuscleGroup.CHEST, 8), MuscleSetCount(MajorMuscleGroup.TRICEPS, 4)),
        branchUi.templates.first().muscleSetCounts,
      )

      // Active draft blocks direct launch.
      hub.snapshotFlow.value = hub.snapshotFlow.value.copy(
        draftSummary = DraftSummary("d_1", DerivedDraftState.ACTIVE, "Push A", SyntheticFixtures.DEFAULT_DATE, 1, 5),
      )
      advanceUntilIdle()
      vm.onEvent(TodayHubUiEvent.NextExpectedQuickLaunchClicked("tpl_1"))
      advanceUntilIdle()
      assertTrue(startDraft.recordedStarts.isEmpty())

      // Back to IDLE -> StartDraftUseCase error surfaces actionErrorMessage.
      hub.snapshotFlow.value = hub.snapshotFlow.value.copy(draftSummary = null)
      advanceUntilIdle()
      startDraft.nextResult = AppResult.Err(AppError.Conflict("ACTIVE_DRAFT", "Draft conflict"))
      vm.onEvent(TodayHubUiEvent.NextExpectedQuickLaunchClicked("tpl_1"))
      advanceUntilIdle()
      assertEquals("Draft conflict", vm.uiState.value.actionErrorMessage)
      assertEquals(1, startDraft.recordedStarts.size)

      // Success emits Navigate(ActiveWorkout, START_WORKOUT).
      startDraft.nextResult = AppResult.Ok("draft_new")
      vm.onEvent(TodayHubUiEvent.NextExpectedQuickLaunchClicked("tpl_1"))
      advanceUntilIdle()
      assertEquals(
        TodayHubUiEffect.Navigate(NavRoute.ActiveWorkout, wormholeKind = WormholeTransitionKind.START_WORKOUT),
        awaitItem(),
      )
      assertEquals(
        LaunchSource.FromTemplate("tpl_1", branchId = "br_1") to EffortLevelSpec.DEFAULT,
        startDraft.recordedStarts.last(),
      )
    }
  }

  @Test
  fun muscleBalance_computesL1AcrossNonInjuredMusclesAndMarksEarlyDataUnderThreeMature() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val base = FakeObserveTodayHubUseCase.defaultSnapshot()
    val earlyMuscles = MajorMuscleGroup.entries.map { group ->
      when (group) {
        MajorMuscleGroup.CHEST -> MuscleHubSummary(group, 100.0, 1.0, 20.0, 0.9, NeglectState.NONE, isColdStart = false)
        MajorMuscleGroup.BACK -> MuscleHubSummary(group, 100.0, 1.0, 20.0, 0.9, NeglectState.NONE, isColdStart = false)
        else -> MuscleHubSummary(group, 0.0, 0.0, 0.0, 1.0, NeglectState.NONE, isColdStart = true)
      }
    }
    val hub = FakeObserveTodayHubUseCase(
      base.copy(
        characterSummary = base.characterSummary.copy(
          seasonalLevel = 2,
          seasonalXp = 100,
          muscleSummaries = earlyMuscles,
        ),
      ),
    )
    val vm = createViewModel(hub, FakeStartDraftUseCase(), FakeDispatcherProvider(dispatcher))
    advanceUntilIdle()

    val earlySummary = (vm.uiState.value.loadState as UiLoadState.Success).data.characterSummary
    val expectedL1 = MajorMuscleGroup.entries.sumOf { group ->
      val actual = if (group == MajorMuscleGroup.CHEST || group == MajorMuscleGroup.BACK) 0.5 else 0.0
      abs(actual - group.defaultNonagonShare)
    }
    val expectedEarlyPct = ((1.0 - 0.5 * expectedL1) * 100.0).roundToInt()
    assertEquals(expectedEarlyPct, earlySummary.balancePercent)
    assertTrue(earlySummary.isBalanceEarlyData)

    // Exclude injured muscle and mature >= 3 muscles -> 100% and EARLY DATA cleared.
    val injured = MajorMuscleGroup.SHOULDERS
    val matureMuscles = MajorMuscleGroup.entries.map { group ->
      if (group == injured) {
        MuscleHubSummary(group, 0.0, 0.0, 0.0, 1.0, NeglectState.NONE, isColdStart = true)
      } else {
        MuscleHubSummary(group, 1000.0 * group.defaultNonagonShare, 1.0, 10.0, 0.9, NeglectState.NONE, isColdStart = false)
      }
    }
    hub.snapshotFlow.value = hub.snapshotFlow.value.copy(
      activeRecoveryWindows = listOf(
        SyntheticFixtures.recoveryWindow(id = "rw_inj", type = RecoveryWindowType.INJURY, targetMuscleIds = setOf(injured)),
      ),
      characterSummary = hub.snapshotFlow.value.characterSummary.copy(muscleSummaries = matureMuscles),
    )
    advanceUntilIdle()

    val matureSummary = (vm.uiState.value.loadState as UiLoadState.Success).data.characterSummary
    assertEquals(100, matureSummary.balancePercent)
    assertFalse(matureSummary.isBalanceEarlyData)
  }
}
