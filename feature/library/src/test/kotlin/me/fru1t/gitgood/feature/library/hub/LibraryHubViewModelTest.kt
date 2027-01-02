package me.fru1t.gitgood.feature.library.hub

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.branches.ActiveBranchHubDetail
import me.fru1t.gitgood.core.contracts.branches.BranchesHubState
import me.fru1t.gitgood.core.contracts.branches.InactiveBranchSummary
import me.fru1t.gitgood.core.contracts.branches.LibraryWorkoutSummary
import me.fru1t.gitgood.core.contracts.branches.TemplateWithCycleStatus
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.nav.LibraryTab
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.usecase.FakeManageBranchCycleUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveBranchesHubUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeStartDraftUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.WorkoutFilterMuscle
import me.fru1t.gitgood.core.ui.components.WorkoutSetRange
import me.fru1t.gitgood.core.ui.components.WorkoutSortBy
import me.fru1t.gitgood.core.ui.components.WorkoutSortDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryHubViewModelTest {

  private fun sampleHubState(hasActiveDraft: Boolean = false): BranchesHubState {
    val activeBranch = SyntheticFixtures.branchWithTemplates(branchId = "branch_active", name = "PPL").branch
    val openCycle = SyntheticFixtures.branchCycle(cycleId = "cycle_1", branchId = "branch_active").cycle
    val inactiveBranch = SyntheticFixtures.branchWithTemplates(branchId = "branch_ul", name = "Upper Lower").branch
    val pushSummary = LibraryWorkoutSummary(
      templateId = "tpl_push",
      name = "Push Day",
      targetedMuscleIds = listOf(MajorMuscleGroup.CHEST),
      exerciseCount = 4,
      estimatedDurationMinutes = 45,
      muscleSetCounts = mapOf(MajorMuscleGroup.CHEST to 10),
      branchId = "branch_active",
      branchName = "PPL",
      isActiveBranch = true,
    )
    val upperSummary = LibraryWorkoutSummary(
      templateId = "tpl_upper",
      name = "Upper Compound",
      targetedMuscleIds = listOf(MajorMuscleGroup.BACK),
      exerciseCount = 5,
      estimatedDurationMinutes = 55,
      muscleSetCounts = mapOf(MajorMuscleGroup.BACK to 14),
      branchId = "branch_ul",
      branchName = "Upper Lower",
      isActiveBranch = false,
    )
    val soloSummary = LibraryWorkoutSummary(
      templateId = "tpl_solo",
      name = "Arm Pump",
      targetedMuscleIds = listOf(MajorMuscleGroup.BICEPS),
      exerciseCount = 3,
      estimatedDurationMinutes = 30,
      muscleSetCounts = mapOf(MajorMuscleGroup.BICEPS to 9),
    )
    return BranchesHubState(
      activeBranch = ActiveBranchHubDetail(
        branch = activeBranch,
        openCycle = openCycle,
        templatesWithStatus = listOf(
          TemplateWithCycleStatus(
            templateId = "tpl_push",
            name = "Push Day",
            status = CycleTemplateStatus.PENDING,
            targetedMuscleIds = listOf(MajorMuscleGroup.CHEST),
            exerciseCount = 4,
            estimatedDurationMinutes = 45,
            muscleSetCounts = mapOf(MajorMuscleGroup.CHEST to 10),
          ),
        ),
        nextExpectedTemplateId = "tpl_push",
      ),
      inactiveBranches = listOf(
        InactiveBranchSummary(
          branch = inactiveBranch,
          templateCount = 1,
          completedCyclesCount = 2,
          templateNames = listOf("Upper Compound"),
          templates = listOf(upperSummary),
        ),
      ),
      allWorkouts = listOf(pushSummary, upperSummary, soloSummary),
      hasActiveDraft = hasActiveDraft,
    )
  }

  private fun createVm(
    observeUseCase: FakeObserveBranchesHubUseCase,
    manageUseCase: FakeManageBranchCycleUseCase = FakeManageBranchCycleUseCase(),
    startDraftUseCase: FakeStartDraftUseCase = FakeStartDraftUseCase(),
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
    dispatcher: TestDispatcher,
  ): LibraryHubViewModel = LibraryHubViewModel(
    observeBranchesHubUseCase = observeUseCase,
    manageBranchCycleUseCase = manageUseCase,
    startDraftUseCase = startDraftUseCase,
    savedStateHandle = savedStateHandle,
    dispatchers = FakeDispatcherProvider(dispatcher),
  )

  @Test
  fun initialTabAndEmptyHubState_staySuccessSoTabsAndCreationStayVisible() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observeUseCase = FakeObserveBranchesHubUseCase(BranchesHubState())
    val vm = createVm(
      observeUseCase = observeUseCase,
      savedStateHandle = SavedStateHandle(mapOf("initialTab" to LibraryTab.EXERCISES)),
      dispatcher = dispatcher,
    )
    advanceUntilIdle()

    assertEquals(LibraryTab.EXERCISES, vm.uiState.value.selectedTab)
    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertNull(content.activeRotation)
    assertTrue(content.inactiveRotations.isEmpty())
    assertEquals(0, content.totalWorkoutsCount)
  }

  @Test
  fun startWorkout_launchesDirectlyFromRotationsAndUsesChoiceSheetOnWorkoutsTab() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observeUseCase = FakeObserveBranchesHubUseCase(sampleHubState(hasActiveDraft = false))
    val startDraftUseCase = FakeStartDraftUseCase()
    val vm = createVm(observeUseCase, startDraftUseCase = startDraftUseCase, dispatcher = dispatcher)
    advanceUntilIdle()

    vm.effects.test {
      vm.onEvent(LibraryHubUiEvent.StartWorkoutDirect("tpl_push", "branch_active"))
      advanceUntilIdle()
      assertEquals(LibraryHubUiEffect.NavigateToActiveWorkout, awaitItem())
      assertEquals(
        listOf(LaunchSource.FromTemplate("tpl_push", "branch_active") to EffortLevelSpec.DEFAULT),
        startDraftUseCase.recordedStarts,
      )

      val content = (vm.uiState.value.loadState as UiLoadState.Success).data
      val attached = content.filteredWorkouts.first { it.templateId == "tpl_upper" }
      vm.onEvent(LibraryHubUiEvent.RequestStartFromWorkoutsTab(attached))
      assertEquals(attached, vm.uiState.value.pendingRotationLaunch)

      vm.onEvent(LibraryHubUiEvent.LaunchPendingStandalone)
      advanceUntilIdle()
      assertNull(vm.uiState.value.pendingRotationLaunch)
      assertEquals(LibraryHubUiEffect.NavigateToActiveWorkout, awaitItem())
      assertEquals(
        LaunchSource.FromTemplate("tpl_upper", null) to EffortLevelSpec.DEFAULT,
        startDraftUseCase.recordedStarts.last(),
      )

      val solo = content.filteredWorkouts.first { it.templateId == "tpl_solo" }
      vm.onEvent(LibraryHubUiEvent.RequestStartFromWorkoutsTab(solo))
      advanceUntilIdle()
      assertEquals(LibraryHubUiEffect.NavigateToActiveWorkout, awaitItem())
      assertEquals(
        LaunchSource.FromTemplate("tpl_solo", null) to EffortLevelSpec.DEFAULT,
        startDraftUseCase.recordedStarts.last(),
      )
    }
  }

  @Test
  fun activeDraftPresent_blocksStartWorkoutAsNoOp() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observeUseCase = FakeObserveBranchesHubUseCase(sampleHubState(hasActiveDraft = true))
    val startDraftUseCase = FakeStartDraftUseCase()
    val vm = createVm(observeUseCase, startDraftUseCase = startDraftUseCase, dispatcher = dispatcher)
    advanceUntilIdle()

    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(content.hasActiveDraft)
    vm.onEvent(LibraryHubUiEvent.StartWorkoutDirect("tpl_push", "branch_active"))
    vm.onEvent(LibraryHubUiEvent.RequestStartFromWorkoutsTab(content.filteredWorkouts.first()))
    advanceUntilIdle()

    assertTrue(startDraftUseCase.recordedStarts.isEmpty())
    assertNull(vm.uiState.value.pendingRotationLaunch)
  }

  @Test
  fun workoutsFilteringSortingAndCycleMutations_delegateCorrectly() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observeUseCase = FakeObserveBranchesHubUseCase(sampleHubState())
    val manageUseCase = FakeManageBranchCycleUseCase()
    val vm = createVm(observeUseCase, manageUseCase = manageUseCase, dispatcher = dispatcher)
    advanceUntilIdle()

    vm.onEvent(LibraryHubUiEvent.FilterMuscleToggled(WorkoutFilterMuscle.ARMS))
    var content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(listOf("tpl_solo"), content.filteredWorkouts.map { it.templateId })

    vm.onEvent(LibraryHubUiEvent.FilterMuscleToggled(null))
    vm.onEvent(LibraryHubUiEvent.SetRangeSelected(WorkoutSetRange.STANDARD_13_18))
    content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(listOf("tpl_upper"), content.filteredWorkouts.map { it.templateId })

    vm.onEvent(LibraryHubUiEvent.SetRangeSelected(WorkoutSetRange.ANY))
    vm.onEvent(LibraryHubUiEvent.SortBySelected(WorkoutSortBy.SETS_DESC))
    content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(WorkoutSortDirection.DESC, content.sortDirection)
    assertEquals(listOf("tpl_upper", "tpl_push", "tpl_solo"), content.filteredWorkouts.map { it.templateId })

    vm.onEvent(LibraryHubUiEvent.SkipCurrentWorkoutClicked)
    advanceUntilIdle()
    vm.onEvent(LibraryHubUiEvent.ActivateRotationClicked("branch_ul"))
    advanceUntilIdle()
    vm.onEvent(LibraryHubUiEvent.RequestDeleteRotation("branch_ul", "Upper Lower"))
    vm.onEvent(LibraryHubUiEvent.ConfirmPendingAction)
    advanceUntilIdle()

    assertTrue("markTemplateSkipped(cycle_1, tpl_push)" in manageUseCase.recordedCalls)
    assertTrue("setActiveBranch(branch_ul)" in manageUseCase.recordedCalls)
    assertTrue("deleteBranch(branch_ul)" in manageUseCase.recordedCalls)

    manageUseCase.nextUnitResult = AppResult.Err(AppError.Conflict("cycle", "Cannot delete active"))
    vm.onEvent(LibraryHubUiEvent.RequestDeleteWorkout("tpl_push", "Push Day"))
    vm.onEvent(LibraryHubUiEvent.ConfirmPendingAction)
    advanceUntilIdle()
    assertEquals("Cannot delete active", vm.uiState.value.actionError)
    assertFalse(vm.uiState.value.isSubmitting)
  }

  @Test
  fun navigationActions_emitExpectedRoutes() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observeUseCase = FakeObserveBranchesHubUseCase(sampleHubState())
    val vm = createVm(observeUseCase, dispatcher = dispatcher)
    advanceUntilIdle()

    vm.effects.test {
      vm.onEvent(LibraryHubUiEvent.CreateRotationClicked)
      assertEquals(LibraryHubUiEffect.Navigate(NavRoute.ManualBranchBuilder()), awaitItem())

      vm.onEvent(LibraryHubUiEvent.AiArchitectClicked)
      assertEquals(LibraryHubUiEffect.Navigate(NavRoute.AiBranchArchitect), awaitItem())

      vm.onEvent(LibraryHubUiEvent.CreateWorkoutClicked)
      assertEquals(LibraryHubUiEffect.Navigate(NavRoute.ManualTemplateBuilder()), awaitItem())

      vm.onEvent(LibraryHubUiEvent.AiWorkoutPlannerClicked)
      assertEquals(LibraryHubUiEffect.Navigate(NavRoute.CompetingPlanner()), awaitItem())

      vm.onEvent(LibraryHubUiEvent.EditWorkoutClicked("tpl_push"))
      assertEquals(LibraryHubUiEffect.Navigate(NavRoute.ManualTemplateBuilder(templateId = "tpl_push")), awaitItem())
    }
  }

  @Test
  fun switchAndDeactivateRotation_confirmWhenAtLeastOneCompleteAndBypassAtZeroComplete() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val base = sampleHubState()
    val skippedOnlyActive = base.activeBranch!!.copy(
      templatesWithStatus = listOf(
        TemplateWithCycleStatus(
          templateId = "tpl_push",
          name = "Push Day",
          status = CycleTemplateStatus.SKIPPED,
          targetedMuscleIds = listOf(MajorMuscleGroup.CHEST),
          exerciseCount = 4,
          estimatedDurationMinutes = 45,
          muscleSetCounts = mapOf(MajorMuscleGroup.CHEST to 10),
        ),
      ),
    )
    val observeUseCase = FakeObserveBranchesHubUseCase(base.copy(activeBranch = skippedOnlyActive))
    val manageUseCase = FakeManageBranchCycleUseCase()
    val vm = createVm(observeUseCase, manageUseCase = manageUseCase, dispatcher = dispatcher)
    advanceUntilIdle()

    // 0 COMPLETE (only SKIPPED) -> bypasses confirmation on Deactivate
    vm.onEvent(LibraryHubUiEvent.DeactivateActiveRotationClicked)
    advanceUntilIdle()
    assertNull(vm.uiState.value.pendingConfirmation)
    assertEquals(listOf("setActiveBranch(null)"), manageUseCase.recordedCalls)

    // >= 1 COMPLETE -> SwitchActiveRotation & DeactivateActiveRotation both require confirmation
    val oneCompleteActive = base.activeBranch!!.copy(
      templatesWithStatus = listOf(
        TemplateWithCycleStatus(
          templateId = "tpl_push",
          name = "Push Day",
          status = CycleTemplateStatus.COMPLETE,
          targetedMuscleIds = listOf(MajorMuscleGroup.CHEST),
          exerciseCount = 4,
          estimatedDurationMinutes = 45,
          muscleSetCounts = mapOf(MajorMuscleGroup.CHEST to 10),
        ),
      ),
    )
    observeUseCase.stateFlow.value = base.copy(activeBranch = oneCompleteActive)
    advanceUntilIdle()

    val loaded = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(1, loaded.activeRotation!!.completedCount)

    vm.onEvent(LibraryHubUiEvent.ActivateRotationClicked("branch_ul"))
    assertEquals(
      LibraryHubConfirmation.SwitchActiveRotation(
        targetBranchId = "branch_ul",
        targetBranchName = "Upper Lower",
        activeBranchName = "PPL",
        completedCount = 1,
      ),
      vm.uiState.value.pendingConfirmation,
    )
    vm.onEvent(LibraryHubUiEvent.ConfirmPendingAction)
    advanceUntilIdle()
    assertTrue("setActiveBranch(branch_ul)" in manageUseCase.recordedCalls)

    vm.onEvent(LibraryHubUiEvent.DeactivateActiveRotationClicked)
    assertEquals(
      LibraryHubConfirmation.DeactivateActiveRotation(
        activeBranchName = "PPL",
        completedCount = 1,
      ),
      vm.uiState.value.pendingConfirmation,
    )
    vm.onEvent(LibraryHubUiEvent.ConfirmPendingAction)
    advanceUntilIdle()
    assertEquals("setActiveBranch(null)", manageUseCase.recordedCalls.last())
  }
}
