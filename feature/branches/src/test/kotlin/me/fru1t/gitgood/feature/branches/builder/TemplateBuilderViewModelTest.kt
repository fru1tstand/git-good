package me.fru1t.gitgood.feature.branches.builder

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SelectedMuscleSlotResult
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeBranchTemplateStore
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeManageBranchCycleUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TemplateBuilderViewModelTest {

  private fun createViewModel(
    templateId: String? = null,
    branchTemplateStore: FakeBranchTemplateStore = FakeBranchTemplateStore(),
    exerciseStore: FakeExerciseStore = createFakeExerciseStore(),
    manageUseCase: FakeManageBranchCycleUseCase = FakeManageBranchCycleUseCase(),
    savedStateHandle: SavedStateHandle = if (templateId != null) {
      SavedStateHandle(mapOf("templateId" to templateId))
    } else {
      SavedStateHandle()
    },
    dispatcherProvider: FakeDispatcherProvider = FakeDispatcherProvider(StandardTestDispatcher()),
  ): TemplateBuilderViewModel = TemplateBuilderViewModel(
    branchTemplateStore = branchTemplateStore,
    exerciseStore = exerciseStore,
    preferencesStore = FakePreferencesStore(),
    manageBranchCycleUseCase = manageUseCase,
    savedStateHandle = savedStateHandle,
    dispatchers = dispatcherProvider,
  )

  private fun createFakeExerciseStore(): FakeExerciseStore {
    val (ex1, ver1) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_press_1",
      canonicalName = "Synthetic Barbell Bench Press",
      isHidden = false,
    )
    val (ex2, ver2) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_hidden_2",
      canonicalName = "Synthetic Hidden Fly",
      isHidden = true,
    )
    return FakeExerciseStore(
      initialExercises = listOf(ex1, ex2),
      initialVersions = listOf(ver1, ver2),
      initialFamilies = listOf(SyntheticFixtures.exerciseFamily()),
    )
  }

  @Test
  fun navResultsForExactExerciseAndMuscleSlot_updateLivePreviewAndSave() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val savedStateHandle = SavedStateHandle()
    val manage = FakeManageBranchCycleUseCase().apply {
      nextIdResult = AppResult.Ok("tpl_new_99")
    }
    val vm = createViewModel(
      manageUseCase = manage,
      savedStateHandle = savedStateHandle,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      val initial = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertFalse(initial.isSaveEnabled)

      vm.onEvent(TemplateBuilderUiEvent.AddExerciseOrSlotClicked)
      assertEquals(
        TemplateBuilderUiEffect.Navigate(
          NavRoute.ExerciseSelector(mode = ExerciseSelectorMode.TEMPLATE_BUILDER),
        ),
        awaitItem(),
      )

      savedStateHandle[NavResultKeys.RESULT_SELECTED_EXERCISE_ID] = "ex_press_1"
      advanceUntilIdle()
      assertNull(savedStateHandle.get<String>(NavResultKeys.RESULT_SELECTED_EXERCISE_ID))

      val slot = SelectedMuscleSlotResult(
        majorMuscle = MajorMuscleGroup.BACK,
        subRegion = MuscleSubRegion.LATS,
        movementVerb = MovementVerb.PULLDOWN,
      )
      savedStateHandle[NavResultKeys.RESULT_SELECTED_MUSCLE_SLOT] =
        Json.encodeToString(SelectedMuscleSlotResult.serializer(), slot)
      advanceUntilIdle()
      assertNull(savedStateHandle.get<String>(NavResultKeys.RESULT_SELECTED_MUSCLE_SLOT))

      vm.onEvent(TemplateBuilderUiEvent.NameChanged("Push + Back"))
      val content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals(2, content.items.size)
      assertEquals(TemplateItemType.EXACT_EXERCISE, content.items[0].itemType)
      assertEquals(TemplateItemType.MUSCLE_SLOT, content.items[1].itemType)
      assertTrue(content.targetedMuscles.contains(MajorMuscleGroup.CHEST))
      assertTrue(content.targetedMuscles.contains(MajorMuscleGroup.BACK))
      assertTrue(content.estimatedDurationMinutes > 0)
      assertTrue(content.isSaveEnabled)

      vm.onEvent(TemplateBuilderUiEvent.SaveClicked)
      advanceUntilIdle()
      assertTrue(manage.recordedCalls.contains("saveTemplate(Push + Back)"))
      assertEquals(TemplateBuilderUiEffect.TemplateSaved("tpl_new_99"), awaitItem())
    }
  }

  @Test
  fun minRepsGreaterThanMaxReps_blocksSaveAndFlagsValidationError() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val tpl = SyntheticFixtures.workoutTemplate(id = "tpl_edit_1", name = "Upper A")
    val store = FakeBranchTemplateStore(initialTemplates = listOf(tpl))
    val manage = FakeManageBranchCycleUseCase()
    val vm = createViewModel(
      templateId = "tpl_edit_1",
      branchTemplateStore = store,
      manageUseCase = manage,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    val loaded = (vm.uiState.value.loadState as UiLoadState.Success).data
    val itemId = loaded.items.first().localId
    assertTrue(loaded.isSaveEnabled)

    vm.onEvent(TemplateBuilderUiEvent.ItemReactiveMinChanged(itemId, "15"))
    vm.onEvent(TemplateBuilderUiEvent.ItemReactiveMaxChanged(itemId, "10"))

    val invalid = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertFalse(invalid.isSaveEnabled)
    assertNotNull(invalid.items.first().reactiveRangeError)
    assertTrue(invalid.items.first().reactiveRangeError!!.contains("cannot exceed"))

    vm.onEvent(TemplateBuilderUiEvent.SaveClicked)
    advanceUntilIdle()
    assertTrue(manage.recordedCalls.isEmpty())
    assertNotNull(vm.uiState.value.actionError)
  }

  @Test
  fun supersetPairingReorderWarmupsAndHiddenBadge_behaveDeterministically() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val manage = FakeManageBranchCycleUseCase()
    val vm = createViewModel(
      manageUseCase = manage,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    vm.onEvent(TemplateBuilderUiEvent.NameChanged("Superset Test"))
    vm.onEvent(TemplateBuilderUiEvent.ExercisePicked("ex_hidden_2"))
    vm.onEvent(TemplateBuilderUiEvent.ExercisePicked("ex_press_1"))
    advanceUntilIdle()

    var content = (vm.uiState.value.loadState as UiLoadState.Success).data
    val firstId = content.items[0].localId
    val secondId = content.items[1].localId
    assertTrue(content.items[0].isHiddenExercise)

    vm.onEvent(TemplateBuilderUiEvent.ItemToggleSupersetWithNext(firstId))
    content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertNotNull(content.items[0].supersetGroupId)
    assertEquals(content.items[0].supersetGroupId, content.items[1].supersetGroupId)

    vm.onEvent(TemplateBuilderUiEvent.ItemMoveDown(firstId))
    content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(secondId, content.items[0].localId)
    assertEquals(firstId, content.items[1].localId)

    vm.onEvent(TemplateBuilderUiEvent.ItemUngroupSuperset(firstId))
    content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertNull(content.items[0].supersetGroupId)
    assertNull(content.items[1].supersetGroupId)

    vm.onEvent(TemplateBuilderUiEvent.ItemWarmupCountChanged(firstId, 1))
    content = (vm.uiState.value.loadState as UiLoadState.Success).data
    val itemWithWarmup = content.items.first { it.localId == firstId }
    assertEquals(1, itemWithWarmup.warmupSetCount)
    assertEquals(4, itemWithWarmup.plannedSetRows.size)
  }
}
