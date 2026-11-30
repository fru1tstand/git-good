package me.fru1t.gitgood.feature.branches.planner

import app.cash.turbine.test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.branches.BranchOutputMode
import me.fru1t.gitgood.core.contracts.branches.BranchPrompt
import me.fru1t.gitgood.core.contracts.branches.BranchProposal
import me.fru1t.gitgood.core.contracts.branches.PlanWorkoutUseCase
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.branches.TemplateItemDraft
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SettingsSection
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints
import me.fru1t.gitgood.core.contracts.workout.WorkoutPlanProposal
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.store.FakeCredentialStore
import me.fru1t.gitgood.core.testing.usecase.FakeManageBranchCycleUseCase
import me.fru1t.gitgood.core.testing.usecase.FakePlanWorkoutUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AiBranchArchitectViewModelTest {

  private fun sampleBranchProposal(count: Int = 3): BranchProposal {
    val templates = (1..count).map { day ->
      TemplateDraft(
        name = "Day $day",
        items = listOf(
          TemplateItemDraft(
            itemType = TemplateItemType.MUSCLE_SLOT,
            slotMajorMuscleId = MajorMuscleGroup.CHEST,
            targetSetCount = 3,
            reactiveGoalMin = 8,
            reactiveGoalMax = 12,
          ),
        ),
      )
    }
    return BranchProposal(
      branchName = "Synthetic $count-Day Split",
      outputMode = BranchOutputMode.BRANCH_SKELETON,
      templates = templates,
      balancePreview = FakeManageBranchCycleUseCase.defaultBalancePreview(),
      rationale = "Balanced synthetic split.",
    )
  }

  @Test
  fun stepperStrictlyClampedTo2To7AndSendsPromptOptions() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val planUseCase = FakePlanWorkoutUseCase().apply {
      nextBranchProposal = AppResult.Ok(sampleBranchProposal(3))
    }
    val vm = AiBranchArchitectViewModel(
      planWorkoutUseCase = planUseCase,
      manageBranchCycleUseCase = FakeManageBranchCycleUseCase(),
      credentialStore = FakeCredentialStore(initialApiKey = "test-key"),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    var content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(4, content.templateCount)

    // Decrement below 2 clamps at 2
    repeat(5) { vm.onEvent(AiBranchArchitectUiEvent.DecrementTemplateCount) }
    content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(2, content.templateCount)
    assertFalse(content.canDecrementTemplateCount)
    assertTrue(content.canIncrementTemplateCount)

    vm.onEvent(AiBranchArchitectUiEvent.SetTemplateCount(0))
    assertEquals(2, (vm.uiState.value.loadState as UiLoadState.Success).data.templateCount)

    // Increment above 7 clamps at 7
    repeat(10) { vm.onEvent(AiBranchArchitectUiEvent.IncrementTemplateCount) }
    content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(7, content.templateCount)
    assertFalse(content.canIncrementTemplateCount)
    assertTrue(content.canDecrementTemplateCount)

    vm.onEvent(AiBranchArchitectUiEvent.SetTemplateCount(12))
    assertEquals(7, (vm.uiState.value.loadState as UiLoadState.Success).data.templateCount)

    vm.onEvent(AiBranchArchitectUiEvent.SetTemplateCount(3))
    vm.onEvent(AiBranchArchitectUiEvent.OutputModeChanged(BranchOutputMode.BRANCH_SKELETON))
    vm.onEvent(AiBranchArchitectUiEvent.CatalogScopeChanged(CatalogScope.FULL_CATALOG_AND_WEB))
    vm.onEvent(AiBranchArchitectUiEvent.ToggleFocusMuscle(MajorMuscleGroup.SHOULDERS))
    vm.onEvent(AiBranchArchitectUiEvent.ToggleEquipmentFilter(EquipmentType.DUMBBELL))
    vm.onEvent(AiBranchArchitectUiEvent.GoalPromptChanged("3-day hypertrophy"))

    vm.onEvent(AiBranchArchitectUiEvent.GenerateProposal)
    advanceUntilIdle()

    val recordedPrompt = planUseCase.recordedBranchCalls.single().first
    assertEquals(3, recordedPrompt.templateCount)
    assertEquals(BranchOutputMode.BRANCH_SKELETON, recordedPrompt.outputMode)
    assertEquals(CatalogScope.FULL_CATALOG_AND_WEB, recordedPrompt.catalogScope)
    assertEquals(FocusPriority.FOCUS, recordedPrompt.focusOverrides[MajorMuscleGroup.SHOULDERS])
    assertTrue(recordedPrompt.goalPrompt.contains("3-day hypertrophy"))
    assertTrue(recordedPrompt.goalPrompt.contains("DUMBBELL"))
  }

  @Test
  fun cancelGeneration_cancelsInFlightCoroutineCleanly() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val gate = CompletableDeferred<AppResult<BranchProposal>>()
    var cancelled = false

    val planUseCase = object : PlanWorkoutUseCase {
      override suspend fun generateLocal(constraints: PlannerConstraints): WorkoutPlanProposal =
        FakePlanWorkoutUseCase.defaultWorkoutProposal(true)

      override suspend fun generateGemini(
        constraints: PlannerConstraints,
        refinement: String?,
      ): AppResult<WorkoutPlanProposal> = AppResult.Err(AppError.Offline)

      override suspend fun generateBranchGemini(
        prompt: BranchPrompt,
        refinement: String?,
      ): AppResult<BranchProposal> {
        try {
          return gate.await()
        } catch (e: kotlinx.coroutines.CancellationException) {
          cancelled = true
          throw e
        }
      }
    }

    val vm = AiBranchArchitectViewModel(
      planWorkoutUseCase = planUseCase,
      manageBranchCycleUseCase = FakeManageBranchCycleUseCase(),
      credentialStore = FakeCredentialStore(initialApiKey = "test-key"),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    vm.onEvent(AiBranchArchitectUiEvent.GenerateProposal)
    runCurrent()

    var content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(content.proposalState is UiLoadState.Loading)

    vm.onEvent(AiBranchArchitectUiEvent.CancelGeneration)
    runCurrent()

    assertTrue(cancelled)
    content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(content.proposalState is UiLoadState.Empty)
  }

  @Test
  fun schemaInvalidAndAuthErrors_surfaceBannerAndOpenManualOrSaveAtomic() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val proposal = sampleBranchProposal(4)
    val planUseCase = FakePlanWorkoutUseCase().apply {
      nextBranchProposal = AppResult.Err(AppError.SchemaInvalid("bad template count"))
    }
    val manage = FakeManageBranchCycleUseCase().apply {
      nextIdResult = AppResult.Ok("branch_atomic_1")
    }
    val vm = AiBranchArchitectViewModel(
      planWorkoutUseCase = planUseCase,
      manageBranchCycleUseCase = manage,
      credentialStore = FakeCredentialStore(initialApiKey = null),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      var content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertNotNull(content.authConfigWarning)

      vm.onEvent(AiBranchArchitectUiEvent.ConfigureGeminiClicked)
      assertEquals(
        AiBranchArchitectUiEffect.Navigate(
          NavRoute.Settings(focusSection = SettingsSection.GEMINI_API_KEY),
        ),
        awaitItem(),
      )

      vm.onEvent(AiBranchArchitectUiEvent.GenerateProposal)
      advanceUntilIdle()
      content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertTrue(content.proposalState is UiLoadState.Error)
      assertTrue(content.lastErrorInfo?.isSchemaInvalid == true)

      // Retry succeeds
      planUseCase.nextBranchProposal = AppResult.Ok(proposal)
      vm.onEvent(AiBranchArchitectUiEvent.RetryGeneration)
      advanceUntilIdle()
      content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertTrue(content.proposalState is UiLoadState.Success)

      // Open in Manual Branch Builder
      vm.onEvent(AiBranchArchitectUiEvent.OpenInManualBuilder)
      val openEffect = awaitItem() as AiBranchArchitectUiEffect.OpenProposalInManualBuilder
      assertEquals(proposal, openEffect.proposal)
      assertNotNull(openEffect.route.fromProposalKey)

      // Save & Activate Branch atomically
      vm.onEvent(AiBranchArchitectUiEvent.SaveAndActivateBranch)
      advanceUntilIdle()
      assertTrue(
        manage.recordedCalls.contains(
          "saveBranchProposalAtomic(Synthetic 4-Day Split, setActive=true)",
        ),
      )
      assertEquals(
        AiBranchArchitectUiEffect.BranchSavedAndActivated("branch_atomic_1"),
        awaitItem(),
      )
    }
  }
}
