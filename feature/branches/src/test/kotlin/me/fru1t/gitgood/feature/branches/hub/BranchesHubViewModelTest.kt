package me.fru1t.gitgood.feature.branches.hub

import app.cash.turbine.test
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.branches.ActiveBranchHubDetail
import me.fru1t.gitgood.core.contracts.branches.BranchesHubState
import me.fru1t.gitgood.core.contracts.branches.InactiveBranchSummary
import me.fru1t.gitgood.core.contracts.branches.ObserveBranchesHubUseCase
import me.fru1t.gitgood.core.contracts.branches.StandaloneTemplateSummary
import me.fru1t.gitgood.core.contracts.branches.TemplateWithCycleStatus
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.Branch
import me.fru1t.gitgood.core.model.BranchCycle
import me.fru1t.gitgood.core.model.CycleStatus
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.usecase.FakeManageBranchCycleUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveBranchesHubUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BranchesHubViewModelTest {

  private fun sampleState(): BranchesHubState {
    val activeBranch = Branch(
      id = "branch_active",
      name = "Upper / Lower",
      createdAtUtc = 1_000L,
      updatedAtUtc = 1_000L,
    )
    val openCycle = BranchCycle(
      id = "cycle_1",
      branchId = "branch_active",
      status = CycleStatus.OPEN,
      startedLocalDate = LocalDate.of(2026, 1, 10),
      sequenceIntact = true,
    )
    val tpl1 = TemplateWithCycleStatus(
      templateId = "tpl_upper",
      name = "Upper A",
      status = CycleTemplateStatus.COMPLETE,
      targetedMuscleIds = listOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.BACK),
      exerciseCount = 5,
      estimatedDurationMinutes = 50,
    )
    val tpl2 = TemplateWithCycleStatus(
      templateId = "tpl_lower",
      name = "Lower A",
      status = CycleTemplateStatus.PENDING,
      targetedMuscleIds = listOf(MajorMuscleGroup.LEGS),
      exerciseCount = 4,
      estimatedDurationMinutes = 45,
    )
    return BranchesHubState(
      activeBranch = ActiveBranchHubDetail(
        branch = activeBranch,
        openCycle = openCycle,
        templatesWithStatus = listOf(tpl1, tpl2),
        nextExpectedTemplateId = "tpl_lower",
      ),
      inactiveBranches = listOf(
        InactiveBranchSummary(
          branch = Branch("branch_ppl", "PPL", createdAtUtc = 1_000L, updatedAtUtc = 1_000L),
          templateCount = 3,
          completedCyclesCount = 2,
          templateNames = listOf("Push", "Pull", "Legs"),
        ),
      ),
      standaloneTemplates = listOf(
        StandaloneTemplateSummary(
          templateId = "tpl_solo",
          name = "Arms Blitz",
          targetedMuscleIds = listOf(MajorMuscleGroup.BICEPS, MajorMuscleGroup.TRICEPS),
          exerciseCount = 4,
          estimatedDurationMinutes = 35,
        ),
      ),
    )
  }

  @Test
  fun emptyStateAndCreationRoutes_emitExpectedNavigationEffects() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observe = FakeObserveBranchesHubUseCase(BranchesHubState())
    val manage = FakeManageBranchCycleUseCase()
    val vm = BranchesHubViewModel(observe, manage, FakeDispatcherProvider(dispatcher))

    vm.effects.test {
      advanceUntilIdle()
      assertTrue(vm.uiState.value.loadState is UiLoadState.Empty)

      vm.onEvent(BranchesHubUiEvent.CreateBranchClicked)
      assertEquals(BranchesHubUiEffect.Navigate(NavRoute.ManualBranchBuilder()), awaitItem())

      vm.onEvent(BranchesHubUiEvent.CreateTemplateClicked)
      assertEquals(BranchesHubUiEffect.Navigate(NavRoute.ManualTemplateBuilder()), awaitItem())

      vm.onEvent(BranchesHubUiEvent.AiBranchArchitectClicked)
      assertEquals(BranchesHubUiEffect.Navigate(NavRoute.AiBranchArchitect), awaitItem())

      vm.onEvent(BranchesHubUiEvent.SingleWorkoutPlannerClicked)
      assertEquals(BranchesHubUiEffect.Navigate(NavRoute.CompetingPlanner()), awaitItem())
    }
  }

  @Test
  fun skipResetActivateDeactivateDuplicateDelete_invokeUseCaseAfterConfirmation() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observe = FakeObserveBranchesHubUseCase(sampleState())
    val manage = FakeManageBranchCycleUseCase()
    val vm = BranchesHubViewModel(observe, manage, FakeDispatcherProvider(dispatcher))

    advanceUntilIdle()
    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals("Upper / Lower", content.activeBranch?.branchName)

    vm.onEvent(BranchesHubUiEvent.SkipCurrentWorkoutClicked)
    advanceUntilIdle()
    assertTrue(manage.recordedCalls.contains("markTemplateSkipped(cycle_1, tpl_lower)"))

    vm.onEvent(BranchesHubUiEvent.RequestResetCycle("cycle_1", "Upper / Lower"))
    assertTrue(vm.uiState.value.pendingConfirmation is BranchesHubConfirmation.ResetCycle)
    vm.onEvent(BranchesHubUiEvent.ConfirmPendingAction)
    advanceUntilIdle()
    assertNull(vm.uiState.value.pendingConfirmation)
    assertTrue(manage.recordedCalls.contains("resetCycle(cycle_1)"))

    vm.onEvent(BranchesHubUiEvent.DeactivateActiveBranchClicked)
    advanceUntilIdle()
    assertTrue(manage.recordedCalls.contains("setActiveBranch(null)"))

    vm.onEvent(BranchesHubUiEvent.ActivateBranchClicked("branch_ppl"))
    advanceUntilIdle()
    assertTrue(manage.recordedCalls.contains("setActiveBranch(branch_ppl)"))

    vm.onEvent(BranchesHubUiEvent.DuplicateBranchClicked("branch_ppl"))
    advanceUntilIdle()
    assertTrue(manage.recordedCalls.contains("duplicateBranch(branch_ppl)"))

    vm.onEvent(BranchesHubUiEvent.DuplicateTemplateClicked("tpl_solo"))
    advanceUntilIdle()
    assertTrue(manage.recordedCalls.contains("duplicateTemplate(tpl_solo)"))

    vm.onEvent(BranchesHubUiEvent.RequestDeleteBranch("branch_ppl", "PPL"))
    vm.onEvent(BranchesHubUiEvent.ConfirmPendingAction)
    advanceUntilIdle()
    assertTrue(manage.recordedCalls.contains("deleteBranch(branch_ppl)"))
  }

  @Test
  fun deleteTemplateBlockedAndObserveError_surfaceErrorsCleanly() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    var shouldThrow = true
    val flakyObserve = object : ObserveBranchesHubUseCase {
      override fun observe(): Flow<BranchesHubState> = flow {
        if (shouldThrow) throw IllegalStateException("Read failure")
        emit(sampleState())
      }
    }
    val manage = FakeManageBranchCycleUseCase()
    val vm = BranchesHubViewModel(flakyObserve, manage, FakeDispatcherProvider(dispatcher))

    advanceUntilIdle()
    assertTrue(vm.uiState.value.loadState is UiLoadState.Error)

    shouldThrow = false
    vm.onEvent(BranchesHubUiEvent.RetryLoad)
    advanceUntilIdle()
    assertTrue(vm.uiState.value.loadState is UiLoadState.Success)

    manage.nextUnitResult = AppResult.Err(
      AppError.InvariantBlocked("BRANCH_MIN_TEMPLATES", "Branch requires 2..7 templates."),
    )
    vm.onEvent(BranchesHubUiEvent.RequestDeleteTemplate("tpl_solo", "Arms Blitz"))
    vm.onEvent(BranchesHubUiEvent.ConfirmPendingAction)
    advanceUntilIdle()
    assertEquals("Branch requires 2..7 templates.", vm.uiState.value.actionError)

    vm.onEvent(BranchesHubUiEvent.DismissActionError)
    assertNull(vm.uiState.value.actionError)
  }
}
