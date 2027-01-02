package me.fru1t.gitgood.feature.branches.planner

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.branches.BranchPrompt
import me.fru1t.gitgood.core.contracts.branches.BranchProposal
import me.fru1t.gitgood.core.contracts.branches.PlanWorkoutUseCase
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SettingsSection
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.PlannedExerciseItem
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints
import me.fru1t.gitgood.core.contracts.workout.WorkoutPlanProposal
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.store.FakeCredentialStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeManageBranchCycleUseCase
import me.fru1t.gitgood.core.testing.usecase.FakePlanWorkoutUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeStartDraftUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SingleWorkoutPlannerViewModelTest {

  private fun sampleItem(id: String, name: String): PlannedExerciseItem = PlannedExerciseItem(
    exerciseId = id,
    exerciseVersionId = "${id}_v1",
    canonicalName = name,
    targetSetCount = 3,
    reactiveGoalMin = 8,
    reactiveGoalMax = 12,
    restSeconds = 120,
    predictedAnchor = 60.0,
    predictedReactive = 10,
  )

  private fun sampleProposal(
    title: String,
    items: List<PlannedExerciseItem>,
    isOffline: Boolean,
  ): WorkoutPlanProposal = WorkoutPlanProposal(
    title = title,
    estimatedDurationMinutes = 45,
    exercises = items,
    targetedMuscles = setOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.BACK),
    rationale = "Synthetic rationale",
    isOfflineDeterministic = isOffline,
  )

  @Test
  fun unconfiguredKeyAndOfflineError_keepLocalPlanUsableAndStartWorkout() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val localPlan = sampleProposal(
      title = "Offline Local Plan",
      items = listOf(sampleItem("ex_1", "Synthetic Bench Press")),
      isOffline = true,
    )
    val planUseCase = FakePlanWorkoutUseCase().apply {
      nextLocalProposal = localPlan
      nextGeminiProposal = AppResult.Err(AppError.Offline)
    }
    val startDraft = FakeStartDraftUseCase()
    val manage = FakeManageBranchCycleUseCase().apply {
      nextIdResult = AppResult.Ok("tpl_saved_local")
    }
    val vm = SingleWorkoutPlannerViewModel(
      planWorkoutUseCase = planUseCase,
      manageBranchCycleUseCase = manage,
      startDraftUseCase = startDraft,
      credentialStore = FakeCredentialStore(initialApiKey = null),
      preferencesStore = FakePreferencesStore(),
      savedStateHandle = SavedStateHandle(mapOf("initialEffortSlider" to 4)),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      var content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals(4, content.effortSlider)
      assertTrue(content.localPlanState is UiLoadState.Success)
      assertTrue(content.geminiPlanState is GeminiPlanPanelState.Error)
      assertTrue((content.geminiPlanState as GeminiPlanPanelState.Error).isAuthError)

      vm.onEvent(SingleWorkoutPlannerUiEvent.ConfigureGeminiClicked)
      assertEquals(
        SingleWorkoutPlannerUiEffect.Navigate(
          NavRoute.Settings(focusSection = SettingsSection.GEMINI_API_KEY),
        ),
        awaitItem(),
      )

      // Retry Gemini hits Offline error; Local remains intact
      vm.onEvent(SingleWorkoutPlannerUiEvent.RetryGeminiGeneration)
      advanceUntilIdle()
      content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertTrue(content.localPlanState is UiLoadState.Success)
      val geminiErr = content.geminiPlanState as GeminiPlanPanelState.Error
      assertEquals(AppError.Offline, geminiErr.error)
      assertTrue(geminiErr.isOfflineOrTimeout)

      // Local plan can still Start Workout Now and Save as Template
      vm.onEvent(SingleWorkoutPlannerUiEvent.StartWorkoutNow(PlanSource.LOCAL))
      advanceUntilIdle()
      assertEquals(
        LaunchSource.FromPlan(localPlan, OriginType.LOCAL_PLAN) to 4,
        startDraft.recordedStarts.single(),
      )
      assertEquals(
        SingleWorkoutPlannerUiEffect.Navigate(NavRoute.ActiveWorkout),
        awaitItem(),
      )

      vm.onEvent(SingleWorkoutPlannerUiEvent.RequestSaveAsTemplate(PlanSource.LOCAL))
      vm.onEvent(SingleWorkoutPlannerUiEvent.SaveTemplateNameChanged("Saved Local Split"))
      vm.onEvent(SingleWorkoutPlannerUiEvent.ConfirmSaveAsTemplate)
      advanceUntilIdle()
      assertTrue(manage.recordedCalls.contains("saveTemplate(Saved Local Split)"))
      assertEquals(SingleWorkoutPlannerUiEffect.TemplateSaved("tpl_saved_local"), awaitItem())
    }
  }

  @Test
  fun cancelGeminiGeneration_cancelsInFlightCoroutineCleanly() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val gate = CompletableDeferred<AppResult<WorkoutPlanProposal>>()
    var cancelled = false

    val planUseCase = object : PlanWorkoutUseCase {
      override suspend fun generateLocal(constraints: PlannerConstraints): WorkoutPlanProposal =
        sampleProposal("Local", listOf(sampleItem("ex_1", "Bench")), isOffline = true)

      override suspend fun generateGemini(
        constraints: PlannerConstraints,
        refinement: String?,
      ): AppResult<WorkoutPlanProposal> {
        try {
          return gate.await()
        } catch (e: kotlinx.coroutines.CancellationException) {
          cancelled = true
          throw e
        }
      }

      override suspend fun generateBranchGemini(
        prompt: BranchPrompt,
        refinement: String?,
      ): AppResult<BranchProposal> = AppResult.Err(AppError.Offline)
    }

    val vm = SingleWorkoutPlannerViewModel(
      planWorkoutUseCase = planUseCase,
      manageBranchCycleUseCase = FakeManageBranchCycleUseCase(),
      startDraftUseCase = FakeStartDraftUseCase(),
      credentialStore = FakeCredentialStore(initialApiKey = "valid-key"),
      preferencesStore = FakePreferencesStore(),
      savedStateHandle = SavedStateHandle(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    runCurrent()
    var content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(GeminiPlanPanelState.Loading, content.geminiPlanState)

    vm.onEvent(SingleWorkoutPlannerUiEvent.CancelGeminiGeneration)
    runCurrent()

    assertTrue(cancelled)
    content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(GeminiPlanPanelState.Idle, content.geminiPlanState)
    assertTrue(content.localPlanState is UiLoadState.Success)
  }

  @Test
  fun rerollUnlocked_preservesLockedSlotsAndExcludesUnlocked() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val planUseCase = FakePlanWorkoutUseCase().apply {
      nextLocalProposal = sampleProposal(
        title = "Initial Local",
        items = listOf(
          sampleItem("ex_1", "Locked Bench"),
          sampleItem("ex_2", "Unlocked Row"),
        ),
        isOffline = true,
      )
    }
    val vm = SingleWorkoutPlannerViewModel(
      planWorkoutUseCase = planUseCase,
      manageBranchCycleUseCase = FakeManageBranchCycleUseCase(),
      startDraftUseCase = FakeStartDraftUseCase(),
      credentialStore = FakeCredentialStore(initialApiKey = null),
      preferencesStore = FakePreferencesStore(),
      savedStateHandle = SavedStateHandle(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    vm.onEvent(SingleWorkoutPlannerUiEvent.ToggleLockExercise("ex_1"))
    vm.onEvent(SingleWorkoutPlannerUiEvent.ToggleMuscleFilter(MajorMuscleGroup.CHEST))
    vm.onEvent(SingleWorkoutPlannerUiEvent.ToggleEquipmentFilter(EquipmentType.DUMBBELL))
    vm.onEvent(SingleWorkoutPlannerUiEvent.CatalogScopeChanged(CatalogScope.FULL_CATALOG_AND_WEB))
    vm.onEvent(SingleWorkoutPlannerUiEvent.EffortSliderChanged(15))

    // Simulate generator returning only a replacement unlocked item
    planUseCase.nextLocalProposal = sampleProposal(
      title = "Rerolled Local",
      items = listOf(sampleItem("ex_3", "New Pullover")),
      isOffline = true,
    )
    vm.onEvent(SingleWorkoutPlannerUiEvent.RerollUnlocked(PlanSource.LOCAL))
    advanceUntilIdle()

    val lastConstraints = planUseCase.recordedLocalCalls.last()
    assertEquals(setOf("ex_1"), lastConstraints.lockedExerciseIds)
    assertEquals(setOf("ex_2"), lastConstraints.excludedExerciseIds)
    assertEquals(setOf(MajorMuscleGroup.CHEST), lastConstraints.targetMuscles)
    assertEquals(setOf(EquipmentType.DUMBBELL), lastConstraints.availableEquipment)
    assertEquals(CatalogScope.FULL_CATALOG_AND_WEB, lastConstraints.catalogScope)
    assertEquals(EffortLevelSpec.MAX, lastConstraints.effortSlider)

    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    val localRows = (content.localPlanState as UiLoadState.Success).data.exercises
    assertEquals(listOf("ex_1", "ex_3"), localRows.map { it.exerciseId })
    assertTrue(localRows.first().isLocked)
  }

  @Test
  fun schemaInvalidError_surfacesErrorBannerWhileKeepingLocalAvailable() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val planUseCase = FakePlanWorkoutUseCase().apply {
      nextLocalProposal = sampleProposal("Local", listOf(sampleItem("ex_1", "Squat")), isOffline = true)
      nextGeminiProposal = AppResult.Err(AppError.SchemaInvalid("missing exercises array"))
    }
    val vm = SingleWorkoutPlannerViewModel(
      planWorkoutUseCase = planUseCase,
      manageBranchCycleUseCase = FakeManageBranchCycleUseCase(),
      startDraftUseCase = FakeStartDraftUseCase(),
      credentialStore = FakeCredentialStore(initialApiKey = "key-1"),
      preferencesStore = FakePreferencesStore(),
      savedStateHandle = SavedStateHandle(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(content.localPlanState is UiLoadState.Success)
    val err = content.geminiPlanState as GeminiPlanPanelState.Error
    assertTrue(err.isSchemaInvalid)
    assertTrue(err.message.contains("missing exercises array"))
  }

  @Test
  fun mapper_neverEmitsTemplateSupersetsEvenIfProposalHasSupersetFields() {
    val item = sampleItem("ex_1", "Bench").copy(isSupersetPartner = true, supersetGroupIndex = 0)
    val proposal = sampleProposal("Push", listOf(item), isOffline = true)
    val ui = SingleWorkoutPlannerUiMapper.mapProposal(
      proposal = proposal,
      source = PlanSource.LOCAL,
      lockedExerciseIds = emptySet(),
      unitSystem = me.fru1t.gitgood.core.model.UnitSystem.IMPERIAL,
    )
    val draft = SingleWorkoutPlannerUiMapper.toTemplateDraft("Push", proposal)

    assertEquals(false, ui.exercises.single().isSupersetPartner)
    assertEquals(null, ui.exercises.single().supersetGroupIndex)
    assertEquals(null, draft.items.single().supersetGroupId)
  }
}
