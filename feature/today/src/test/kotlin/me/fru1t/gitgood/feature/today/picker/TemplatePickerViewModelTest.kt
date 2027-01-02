package me.fru1t.gitgood.feature.today.picker

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.InactiveBranchPickerGroup
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.MuscleHubSummary
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerItem
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerState
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.usecase.FakeObserveTemplatePickerUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeStartDraftUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.MajorLiftingMuscle
import me.fru1t.gitgood.core.ui.components.WorkoutFilterMuscle
import me.fru1t.gitgood.core.ui.components.WorkoutSortBy
import me.fru1t.gitgood.core.ui.components.WorkoutSortDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TemplatePickerViewModelTest {

  private fun sampleTemplate(
    id: String,
    name: String,
    muscles: List<MajorMuscleGroup> = listOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.TRICEPS),
    muscleSetCounts: Map<MajorMuscleGroup, Int> = mapOf(MajorMuscleGroup.CHEST to 6, MajorMuscleGroup.TRICEPS to 3),
    status: CycleTemplateStatus? = null,
  ): TemplatePickerItem = TemplatePickerItem(
    templateId = id,
    name = name,
    targetedMuscleIds = muscles,
    exerciseCount = 4,
    hasMuscleSlots = true,
    estimatedDurationMinutes = 45,
    cycleStatus = status,
    muscleSetCounts = muscleSetCounts,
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
  fun rotationsWorkoutsAndVibesDeck_filtersArmsAndExpandsArmsStageSlots() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val tplUpper = sampleTemplate("tpl_upper", "Upper A", status = CycleTemplateStatus.PENDING)
    val tplLower = sampleTemplate(
      id = "tpl_lower",
      name = "Lower A",
      muscles = listOf(MajorMuscleGroup.LEGS, MajorMuscleGroup.CORE),
      muscleSetCounts = mapOf(MajorMuscleGroup.LEGS to 10, MajorMuscleGroup.CORE to 4),
      status = CycleTemplateStatus.COMPLETE,
    )
    val tplPplPush = sampleTemplate(
      id = "tpl_ppl_push",
      name = "PPL Push",
      muscles = listOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.SHOULDERS),
      muscleSetCounts = mapOf(MajorMuscleGroup.CHEST to 9, MajorMuscleGroup.SHOULDERS to 6),
    )
    val tplArms = sampleTemplate(
      id = "tpl_arms_day",
      name = "Gun Show",
      muscles = listOf(MajorMuscleGroup.BICEPS, MajorMuscleGroup.FOREARMS),
      muscleSetCounts = mapOf(MajorMuscleGroup.BICEPS to 6, MajorMuscleGroup.FOREARMS to 4),
    )
    val startDraft = FakeStartDraftUseCase()
    val (vm, _) = createViewModel(
      pickerState = TemplatePickerState(
        activeBranchId = "branch_1",
        activeBranchName = "Upper / Lower",
        nextExpectedTemplate = tplUpper,
        bestFitTemplate = tplLower,
        branchTemplates = listOf(tplUpper, tplLower),
        inactiveBranches = listOf(
          InactiveBranchPickerGroup("branch_2", "PPL Split", listOf(tplPplPush)),
        ),
        standaloneTemplates = listOf(tplArms),
        defaultEffortSlider = 9,
        hasAnyCommitsForCopy = true,
        muscleReadinessPct = mapOf(
          MajorMuscleGroup.BICEPS to 40,
          MajorMuscleGroup.TRICEPS to 80,
          MajorMuscleGroup.FOREARMS to 90,
        ),
      ),
      startDraft = startDraft,
      savedStateHandle = SavedStateHandle(mapOf("preselectedTemplateId" to "tpl_lower")),
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      val content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals(PickerDeckMode.ROTATIONS, content.selectedMode)
      assertEquals(PlayerVisualMode.MALE, content.playerVisualMode)
      assertEquals("Upper / Lower", content.activeBranchName)
      assertEquals(1, content.inactiveBranches.size)
      assertTrue(content.bestFitTemplate?.isPreselected == true)
      assertEquals(100, content.vibeMuscleReadinessPct[MajorLiftingMuscle.CHEST])
      assertEquals(70, content.vibeMuscleReadinessPct[MajorLiftingMuscle.ARMS])

      // Workouts multi-select AND muscle filtering via WorkoutFilterMuscle
      vm.onEvent(TemplatePickerUiEvent.DeckModeSelected(PickerDeckMode.WORKOUTS))
      vm.onEvent(TemplatePickerUiEvent.FilterMuscleToggled(WorkoutFilterMuscle.ARMS))
      val armsFiltered = (vm.uiState.value.loadState as UiLoadState.Success).data.filteredWorkouts
      assertEquals(listOf("tpl_arms_day", "tpl_upper"), armsFiltered.map { it.templateId })

      vm.onEvent(TemplatePickerUiEvent.FilterMuscleToggled(null))
      vm.onEvent(TemplatePickerUiEvent.FilterMuscleToggled(WorkoutFilterMuscle.CHEST))
      vm.onEvent(TemplatePickerUiEvent.FilterMuscleToggled(WorkoutFilterMuscle.SHOULDERS))
      val filtered = (vm.uiState.value.loadState as UiLoadState.Success).data.filteredWorkouts
      assertEquals(listOf("tpl_ppl_push"), filtered.map { it.templateId })

      // Sort direction toggling (#8)
      vm.onEvent(TemplatePickerUiEvent.FilterMuscleToggled(null))
      val ascNames = (vm.uiState.value.loadState as UiLoadState.Success).data.filteredWorkouts.map { it.name }
      assertEquals(ascNames.sortedBy { it.lowercase() }, ascNames)
      vm.onEvent(TemplatePickerUiEvent.SortBySelected(WorkoutSortBy.NAME_AZ))
      val descContent = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals(WorkoutSortDirection.DESC, descContent.sortDirection)
      assertEquals(ascNames.sortedByDescending { it.lowercase() }, descContent.filteredWorkouts.map { it.name })
      vm.onEvent(TemplatePickerUiEvent.SortBySelected(WorkoutSortBy.SETS_DESC))
      assertEquals(WorkoutSortDirection.DESC, (vm.uiState.value.loadState as UiLoadState.Success).data.sortDirection)
      vm.onEvent(TemplatePickerUiEvent.SortBySelected(WorkoutSortBy.SETS_DESC))
      assertEquals(WorkoutSortDirection.ASC, (vm.uiState.value.loadState as UiLoadState.Success).data.sortDirection)

      // Launch inactive rotation template with explicit branchId
      vm.onEvent(TemplatePickerUiEvent.TemplateSelected("tpl_ppl_push", isBranchTemplate = true, explicitBranchId = "branch_2"))
      advanceUntilIdle()
      assertEquals(
        LaunchSource.FromTemplate("tpl_ppl_push", "branch_2") to EffortLevelSpec.MAX,
        startDraft.recordedStarts.last(),
      )
      assertEquals(TemplatePickerUiEffect.NavigateToActiveWorkout, awaitItem())

      // Vibes: Pick Muscles (BACK + ARMS) -> expands ARMS into [BICEPS, TRICEPS]
      vm.onEvent(TemplatePickerUiEvent.DeckModeSelected(PickerDeckMode.VIBES))
      vm.onEvent(TemplatePickerUiEvent.VibeMuscleToggled(MajorLiftingMuscle.BACK))
      vm.onEvent(TemplatePickerUiEvent.VibeMuscleToggled(MajorLiftingMuscle.ARMS))
      vm.onEvent(TemplatePickerUiEvent.StageMuscleSlotsClicked)
      advanceUntilIdle()
      assertEquals(
        LaunchSource.FromMuscles(
          listOf(MajorMuscleGroup.BACK, MajorMuscleGroup.BICEPS, MajorMuscleGroup.TRICEPS),
        ) to EffortLevelSpec.MAX,
        startDraft.recordedStarts.last(),
      )
      assertEquals(TemplatePickerUiEffect.NavigateToActiveWorkout, awaitItem())
    }
  }

  @Test
  fun blankSlatePlanNewRotationAndPickedCommitResult_launchCorrectRoutes() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val startDraft = FakeStartDraftUseCase()
    val savedStateHandle = SavedStateHandle()
    val (vm, _) = createViewModel(
      pickerState = TemplatePickerState(defaultEffortSlider = 4, hasAnyCommitsForCopy = true),
      startDraft = startDraft,
      savedStateHandle = savedStateHandle,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      assertTrue(vm.uiState.value.loadState is UiLoadState.Empty)

      vm.onEvent(TemplatePickerUiEvent.PlanWithAiLocalClicked)
      assertEquals(
        TemplatePickerUiEffect.Navigate(NavRoute.CompetingPlanner(initialEffortSlider = 4)),
        awaitItem(),
      )

      vm.onEvent(TemplatePickerUiEvent.CreateRotationClicked)
      assertEquals(
        TemplatePickerUiEffect.Navigate(NavRoute.ManualBranchBuilder()),
        awaitItem(),
      )

      vm.onEvent(TemplatePickerUiEvent.EditRotationClicked("branch_1"))
      assertEquals(
        TemplatePickerUiEffect.Navigate(NavRoute.ManualBranchBuilder(branchId = "branch_1")),
        awaitItem(),
      )

      vm.onEvent(TemplatePickerUiEvent.EditTemplateClicked("tpl_upper"))
      assertEquals(
        TemplatePickerUiEffect.Navigate(NavRoute.ManualTemplateBuilder(templateId = "tpl_upper")),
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
        LaunchSource.FromCopyCommit("commit_picked_42") to 4,
        startDraft.recordedStarts.first(),
      )
      assertEquals(TemplatePickerUiEffect.NavigateToActiveWorkout, awaitItem())

      vm.onEvent(TemplatePickerUiEvent.BlankSlateClicked)
      advanceUntilIdle()
      assertEquals(LaunchSource.BlankSlate to 4, startDraft.recordedStarts[1])
      assertEquals(TemplatePickerUiEffect.NavigateToActiveWorkout, awaitItem())
    }
  }

  @Test
  fun muscleSummariesAndStickFigureMode_propagateToVibeNodesAndArmsRollup() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val (vm, observe) = createViewModel(
      pickerState = TemplatePickerState(
        playerVisualMode = PlayerVisualMode.STICK,
        muscleSummaries = listOf(
          MuscleHubSummary(
            muscleId = MajorMuscleGroup.CHEST,
            capacity42d = 20.0,
            acute7d = 5.0,
            freshness = 0.88,
            nonagonNormalizedScore = 1.1,
            neglectState = NeglectState.NONE,
            isColdStart = false,
            readinessPct = 88f,
            seasonalLevel = 11,
            lifetimeLevel = 23,
          ),
          MuscleHubSummary(
            muscleId = MajorMuscleGroup.BICEPS,
            capacity42d = 12.0,
            acute7d = 6.0,
            freshness = 0.70,
            nonagonNormalizedScore = 0.9,
            neglectState = NeglectState.NONE,
            isColdStart = false,
            readinessPct = 70f,
            seasonalLevel = 8,
            lifetimeLevel = 16,
          ),
          MuscleHubSummary(
            muscleId = MajorMuscleGroup.TRICEPS,
            capacity42d = 12.0,
            acute7d = 2.0,
            freshness = 0.90,
            nonagonNormalizedScore = 1.0,
            neglectState = NeglectState.NONE,
            isColdStart = false,
            readinessPct = 90f,
            seasonalLevel = 10,
            lifetimeLevel = 20,
          ),
        ),
      ),
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    val emptyContent = vm.uiState.value.emptyContent!!
    assertEquals(PlayerVisualMode.STICK, emptyContent.playerVisualMode)
    assertEquals(11, emptyContent.vibeMuscleNodes[MajorMuscleGroup.CHEST]?.seasonalLevel)
    assertEquals(23, emptyContent.vibeMuscleNodes[MajorMuscleGroup.CHEST]?.lifetimeLevel)
    assertEquals(88f, emptyContent.vibeMuscleNodes[MajorMuscleGroup.CHEST]?.freshnessPct)
    assertEquals(80f, emptyContent.vibeArmsNode?.freshnessPct)
    assertEquals(9, emptyContent.vibeArmsNode?.seasonalLevel)

    observe.stateFlow.value = observe.stateFlow.value.copy(playerVisualMode = PlayerVisualMode.FEMALE)
    advanceUntilIdle()
    assertEquals(PlayerVisualMode.FEMALE, vm.uiState.value.emptyContent?.playerVisualMode)
  }
}
