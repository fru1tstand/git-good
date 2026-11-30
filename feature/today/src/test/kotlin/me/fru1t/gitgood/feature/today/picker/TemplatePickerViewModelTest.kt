package me.fru1t.gitgood.feature.today.picker

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerItem
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerState
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.usecase.FakeObserveTemplatePickerUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeStartDraftUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TemplatePickerViewModelTest {

  private fun sampleTemplate(
    id: String,
    name: String,
    status: CycleTemplateStatus? = null,
  ): TemplatePickerItem = TemplatePickerItem(
    templateId = id,
    name = name,
    targetedMuscleIds = listOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.TRICEPS),
    exerciseCount = 5,
    hasMuscleSlots = true,
    estimatedDurationMinutes = 50,
    cycleStatus = status,
  )

  private fun createViewModel(
    pickerState: TemplatePickerState = TemplatePickerState(),
    startDraft: FakeStartDraftUseCase = FakeStartDraftUseCase(),
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
    dispatcherProvider: FakeDispatcherProvider = FakeDispatcherProvider(StandardTestDispatcher()),
  ): Pair<TemplatePickerViewModel, FakeObserveTemplatePickerUseCase> {
    val observe = FakeObserveTemplatePickerUseCase(pickerState)
    val vm = TemplatePickerViewModel(
      observeTemplatePickerUseCase = observe,
      startDraftUseCase = startDraft,
      savedStateHandle = savedStateHandle,
      dispatchers = dispatcherProvider,
    )
    return vm to observe
  }

  @Test
  fun preselectedTemplateAndEffortSlider_areHonoredAndPassedToStartDraft() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val tplUpper = sampleTemplate("tpl_upper", "Upper A", CycleTemplateStatus.PENDING)
    val tplLower = sampleTemplate("tpl_lower", "Lower A", CycleTemplateStatus.PENDING)
    val startDraft = FakeStartDraftUseCase()
    val (vm, _) = createViewModel(
      pickerState = TemplatePickerState(
        activeBranchId = "branch_1",
        nextExpectedTemplate = tplUpper,
        bestFitTemplate = tplLower,
        branchTemplates = listOf(tplUpper, tplLower),
        defaultEffortSlider = 5,
        hasAnyCommitsForCopy = true,
      ),
      startDraft = startDraft,
      savedStateHandle = SavedStateHandle(mapOf("preselectedTemplateId" to "tpl_lower")),
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      val content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals("tpl_lower", content.preselectedTemplateId)
      assertTrue(content.bestFitTemplate?.isPreselected == true)
      assertTrue(content.effortTargetLabel.contains("+2.0% overload"))
      assertTrue(content.effortTargetLabel.contains("1.5 RIR"))

      vm.onEvent(TemplatePickerUiEvent.EffortSliderChanged(10))
      val updated = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals(10, updated.effortSlider)
      assertTrue(updated.effortTargetLabel.contains("+4.0% overload"))
      assertTrue(updated.effortTargetLabel.contains("0.0 RIR"))

      vm.onEvent(TemplatePickerUiEvent.TemplateSelected("tpl_lower", isBranchTemplate = true))
      advanceUntilIdle()
      assertEquals(
        listOf(LaunchSource.FromTemplate("tpl_lower", "branch_1") to 10),
        startDraft.recordedStarts,
      )
      assertEquals(TemplatePickerUiEffect.NavigateToActiveWorkout, awaitItem())
    }
  }

  @Test
  fun blankSlatePlanAndPickedCommitResult_launchCorrectRoutes() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val startDraft = FakeStartDraftUseCase()
    val savedStateHandle = SavedStateHandle()
    val (vm, _) = createViewModel(
      pickerState = TemplatePickerState(hasAnyCommitsForCopy = true),
      startDraft = startDraft,
      savedStateHandle = savedStateHandle,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      assertTrue(vm.uiState.value.loadState is UiLoadState.Empty)

      vm.onEvent(TemplatePickerUiEvent.EffortSliderChanged(0))
      val emptyContent = vm.uiState.value.emptyContent!!
      assertTrue(emptyContent.effortTargetLabel.contains("0.0% overload"))
      assertTrue(emptyContent.effortTargetLabel.contains("3.0 RIR"))

      vm.onEvent(TemplatePickerUiEvent.PlanWithAiLocalClicked)
      assertEquals(
        TemplatePickerUiEffect.Navigate(NavRoute.CompetingPlanner(initialEffortSlider = 0)),
        awaitItem(),
      )

      vm.onEvent(TemplatePickerUiEvent.CopyCommitClicked)
      assertEquals(
        TemplatePickerUiEffect.Navigate(NavRoute.WorkoutHistory(pickerMode = true)),
        awaitItem(),
      )

      savedStateHandle[NavResultKeys.RESULT_PICKED_COMMIT_ID] = "commit_picked_42"
      advanceUntilIdle()
      assertNull(savedStateHandle.get<String>(NavResultKeys.RESULT_PICKED_COMMIT_ID))
      assertEquals(
        LaunchSource.FromCopyCommit("commit_picked_42") to 0,
        startDraft.recordedStarts.first(),
      )
      assertEquals(TemplatePickerUiEffect.NavigateToActiveWorkout, awaitItem())

      vm.onEvent(TemplatePickerUiEvent.BlankSlateClicked)
      advanceUntilIdle()
      assertEquals(LaunchSource.BlankSlate to 0, startDraft.recordedStarts[1])
      assertEquals(TemplatePickerUiEffect.NavigateToActiveWorkout, awaitItem())
    }
  }
}
