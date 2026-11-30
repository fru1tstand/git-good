package me.fru1t.gitgood.feature.today.stale

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.contracts.workout.PendingDebriefRef
import me.fru1t.gitgood.core.contracts.workout.StaleAction
import me.fru1t.gitgood.core.contracts.workout.StaleResolution
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeBranchTemplateStore
import me.fru1t.gitgood.core.testing.store.FakeDraftStore
import me.fru1t.gitgood.core.testing.usecase.FakeResolveStaleDraftUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StaleDraftViewModelTest {

  private fun createViewModel(
    draftStore: FakeDraftStore,
    branchTemplateStore: FakeBranchTemplateStore = FakeBranchTemplateStore(
      initialTemplates = listOf(SyntheticFixtures.workoutTemplate(id = "tpl_upper_1", name = "Upper A")),
    ),
    resolveUseCase: FakeResolveStaleDraftUseCase = FakeResolveStaleDraftUseCase(),
    draftId: String = "draft_1",
    dispatcherProvider: FakeDispatcherProvider = FakeDispatcherProvider(StandardTestDispatcher()),
  ): StaleDraftViewModel = StaleDraftViewModel(
    draftStore = draftStore,
    branchTemplateStore = branchTemplateStore,
    resolveStaleDraftUseCase = resolveUseCase,
    savedStateHandle = SavedStateHandle(mapOf("draftId" to draftId)),
    dispatchers = dispatcherProvider,
  )

  @Test
  fun mixedLoggedAndUnloggedSets_exposesCommitCopyCommitOnlyAndDiscard() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val draft = SyntheticFixtures.draftAggregate(
      draftId = "draft_1",
      completedSetCount = 2,
      plannedSetCount = 3,
    )
    val resolveUseCase = FakeResolveStaleDraftUseCase(
      nextResult = AppResult.Ok(
        StaleResolution.CommittedWithDebrief(
          pendingDebrief = PendingDebriefRef("c_1", "seg_1", SyntheticFixtures.DEFAULT_DATE, OriginType.TEMPLATE),
          copiedDraftId = "draft_copy",
        ),
      ),
    )
    val vm = createViewModel(
      draftStore = FakeDraftStore(draft),
      resolveUseCase = resolveUseCase,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      val content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals("Upper A", content.templateName)
      assertEquals(2, content.loggedSetsCount)
      assertEquals(3, content.unloggedSetsCount)
      assertTrue(content.showCommitAndCopyRemaining)
      assertTrue(content.showCommitLoggedOnly)
      assertFalse(content.showCarryForwardPlan)

      vm.onEvent(StaleDraftUiEvent.CommitLoggedAndCopyRemainingClicked)
      advanceUntilIdle()
      assertEquals(listOf("draft_1" to StaleAction.COMMIT_LOGGED_AND_COPY_REMAINING), resolveUseCase.recordedCalls)
      assertEquals(
        StaleDraftUiEffect.NavigateToDebrief("c_1", "seg_1", DebriefLaunchMode.LIVE),
        awaitItem(),
      )
    }
  }

  @Test
  fun allLoggedSets_exposesCommitOnlyAndDiscardWithoutCommitAndCopy() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val draft = SyntheticFixtures.draftAggregate(
      draftId = "draft_1",
      completedSetCount = 3,
      plannedSetCount = 0,
    )
    val resolveUseCase = FakeResolveStaleDraftUseCase(
      nextResult = AppResult.Ok(
        StaleResolution.CommittedWithDebrief(
          pendingDebrief = PendingDebriefRef("c_2", "seg_2", SyntheticFixtures.DEFAULT_DATE, OriginType.TEMPLATE),
        ),
      ),
    )
    val vm = createViewModel(
      draftStore = FakeDraftStore(draft),
      resolveUseCase = resolveUseCase,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      val content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertFalse(content.showCommitAndCopyRemaining)
      assertTrue(content.showCommitLoggedOnly)
      assertFalse(content.showCarryForwardPlan)

      vm.onEvent(StaleDraftUiEvent.CommitLoggedOnlyClicked)
      advanceUntilIdle()
      assertEquals(listOf("draft_1" to StaleAction.COMMIT_LOGGED_ONLY), resolveUseCase.recordedCalls)
      assertEquals(
        StaleDraftUiEffect.NavigateToDebrief("c_2", "seg_2", DebriefLaunchMode.LIVE),
        awaitItem(),
      )
    }
  }

  @Test
  fun zeroLoggedSets_exposesCarryForwardAndDiscardAndNavigatesToActiveWorkout() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val draft = SyntheticFixtures.draftAggregate(
      draftId = "draft_1",
      completedSetCount = 0,
      plannedSetCount = 4,
    )
    val resolveUseCase = FakeResolveStaleDraftUseCase(
      nextResult = AppResult.Ok(StaleResolution.CarriedForward("draft_1")),
    )
    val vm = createViewModel(
      draftStore = FakeDraftStore(draft),
      resolveUseCase = resolveUseCase,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      val content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertFalse(content.showCommitAndCopyRemaining)
      assertFalse(content.showCommitLoggedOnly)
      assertTrue(content.showCarryForwardPlan)

      vm.onEvent(StaleDraftUiEvent.CarryForwardPlanClicked)
      advanceUntilIdle()
      assertEquals(listOf("draft_1" to StaleAction.CARRY_FORWARD_PLAN), resolveUseCase.recordedCalls)
      assertEquals(StaleDraftUiEffect.NavigateToActiveWorkout, awaitItem())
    }
  }

  @Test
  fun discardRequiresConfirmationAndErrorPreservesModal() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val draft = SyntheticFixtures.draftAggregate(draftId = "draft_1", completedSetCount = 1, plannedSetCount = 1)
    val resolveUseCase = FakeResolveStaleDraftUseCase(
      nextResult = AppResult.Err(AppError.Conflict("TX_FAIL", "Retry needed")),
    )
    val vm = createViewModel(
      draftStore = FakeDraftStore(draft),
      resolveUseCase = resolveUseCase,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      vm.onEvent(StaleDraftUiEvent.CommitLoggedOnlyClicked)
      advanceUntilIdle()
      val afterError = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals("Retry needed", afterError.inlineError)

      vm.onEvent(StaleDraftUiEvent.DiscardClicked)
      assertTrue((vm.uiState.value.loadState as UiLoadState.Success).data.showDiscardConfirmation)

      resolveUseCase.nextResult = AppResult.Ok(StaleResolution.Discarded)
      vm.onEvent(StaleDraftUiEvent.ConfirmDiscardClicked)
      advanceUntilIdle()
      assertEquals(StaleDraftUiEffect.DismissToTodayHub, awaitItem())
    }
  }
}
