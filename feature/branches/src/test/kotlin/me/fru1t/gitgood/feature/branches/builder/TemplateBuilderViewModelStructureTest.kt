package me.fru1t.gitgood.feature.branches.builder

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeBranchTemplateStore
import me.fru1t.gitgood.core.testing.usecase.FakeManageBranchCycleUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TemplateBuilderViewModelStructureTest {

  @Test
  fun blankNameWithItems_enablesSaveAndOpensSettingsDrawerOnSave_plusCardioToggleAndReorder() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val manage = FakeManageBranchCycleUseCase()
    val vm = createTemplateBuilderViewModel(
      manageUseCase = manage,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(TemplateBuilderUiEvent.QuickAddMuscleSlot(MajorMuscleGroup.CHEST))
    vm.onEvent(TemplateBuilderUiEvent.QuickAddMuscleSlot(MajorMuscleGroup.BACK))
    advanceUntilIdle()

    var content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(content.isSaveEnabled)
    assertTrue(vm.uiState.value.isSettingsDrawerOpen)
    assertTrue(vm.uiState.value.focusNameOnDrawerOpen)

    vm.onEvent(TemplateBuilderUiEvent.CloseSettingsDrawer)
    assertFalse(vm.uiState.value.isSettingsDrawerOpen)

    vm.onEvent(TemplateBuilderUiEvent.SaveClicked)
    advanceUntilIdle()
    assertTrue(vm.uiState.value.isSettingsDrawerOpen)
    assertTrue(vm.uiState.value.focusNameOnDrawerOpen)
    assertFalse(manage.recordedCalls.any { it.startsWith("saveTemplate") })

    val firstId = content.items[0].localId
    val secondId = content.items[1].localId
    vm.onEvent(TemplateBuilderUiEvent.ItemsReordered(listOf(secondId, firstId)))
    vm.onEvent(TemplateBuilderUiEvent.MuscleSlotMuscleChanged(firstId, MajorMuscleGroup.CARDIO))
    vm.onEvent(TemplateBuilderUiEvent.MuscleSlotMuscleChanged(firstId, MajorMuscleGroup.LEGS))
    advanceUntilIdle()

    content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(listOf(secondId, firstId), content.items.map { it.localId })
    val toggled = content.items[1]
    assertEquals(MajorMuscleGroup.LEGS, toggled.slotMajorMuscle)
    assertEquals(3, toggled.targetSetCount)
    assertEquals("8", toggled.reactiveGoalMinText)
    assertEquals("12", toggled.reactiveGoalMaxText)
    assertNull(toggled.reactiveRangeError)
  }

  @Test
  fun editModeStartsWithDrawerClosed_andMuscleSlotSelectionClosesSheet() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val tpl = SyntheticFixtures.workoutTemplate(id = "tpl_edit_2", name = "Push")
    val vm = createTemplateBuilderViewModel(
      templateId = "tpl_edit_2",
      branchTemplateStore = FakeBranchTemplateStore(initialTemplates = listOf(tpl)),
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()
    assertFalse(vm.uiState.value.isSettingsDrawerOpen)
    assertFalse(vm.uiState.value.focusNameOnDrawerOpen)

    vm.onEvent(TemplateBuilderUiEvent.QuickAddMuscleSlot(MajorMuscleGroup.CHEST))
    advanceUntilIdle()
    val slotId = (vm.uiState.value.loadState as UiLoadState.Success).data.items.last().localId

    vm.onEvent(TemplateBuilderUiEvent.OpenItemConfigSheet(slotId))
    assertEquals(slotId, vm.uiState.value.editingItemLocalId)

    vm.onEvent(TemplateBuilderUiEvent.MuscleSlotMuscleChanged(slotId, MajorMuscleGroup.SHOULDERS))
    advanceUntilIdle()
    assertNull(vm.uiState.value.editingItemLocalId)
    val updated = (vm.uiState.value.loadState as UiLoadState.Success).data.items.last()
    assertEquals(MajorMuscleGroup.SHOULDERS, updated.slotMajorMuscle)
  }

  @Test
  fun clearExerciseToSlot_revertsToOriginOrPrimarySlotWithCleanDefaults_whileFamilySlotRemoves() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val savedStateHandle = SavedStateHandle()
    val vm = createTemplateBuilderViewModel(
      savedStateHandle = savedStateHandle,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(TemplateBuilderUiEvent.QuickAddMuscleSlot(MajorMuscleGroup.SHOULDERS))
    vm.onEvent(TemplateBuilderUiEvent.QuickAddMuscleSlot(MajorMuscleGroup.BACK))
    advanceUntilIdle()
    var items = (vm.uiState.value.loadState as UiLoadState.Success).data.items
    val originSlotId = items[0].localId

    vm.onEvent(TemplateBuilderUiEvent.ReplaceMuscleSlotClicked(originSlotId))
    savedStateHandle[NavResultKeys.RESULT_SELECTED_EXERCISE_ID] = "ex_press_1"
    advanceUntilIdle()

    vm.onEvent(TemplateBuilderUiEvent.ItemSetCountChanged(originSlotId, 2))
    vm.onEvent(TemplateBuilderUiEvent.ItemWarmupCountChanged(originSlotId, 2))
    vm.onEvent(TemplateBuilderUiEvent.ItemRestOverrideSet(originSlotId, 90))
    vm.onEvent(TemplateBuilderUiEvent.ItemToggleSupersetWithNext(originSlotId))
    advanceUntilIdle()

    vm.onEvent(TemplateBuilderUiEvent.ClearExerciseToSlot(originSlotId))
    advanceUntilIdle()
    items = (vm.uiState.value.loadState as UiLoadState.Success).data.items
    val reverted = items[0]
    assertEquals(TemplateItemType.MUSCLE_SLOT, reverted.itemType)
    assertEquals(MajorMuscleGroup.SHOULDERS, reverted.slotMajorMuscle)
    assertEquals(3, reverted.targetSetCount)
    assertEquals(0, reverted.warmupSetCount)
    assertNull(reverted.restSecondsOverride)
    assertNull(reverted.supersetGroupId)
    assertNull(items[1].supersetGroupId)

    savedStateHandle[NavResultKeys.RESULT_SELECTED_EXERCISE_ID] = "ex_run_1"
    advanceUntilIdle()
    savedStateHandle[NavResultKeys.RESULT_SELECTED_FAMILY_SLOT] = "fam_cardio_run"
    advanceUntilIdle()
    items = (vm.uiState.value.loadState as UiLoadState.Success).data.items
    val runId = items[2].localId
    val famId = items[3].localId

    vm.onEvent(TemplateBuilderUiEvent.ClearExerciseToSlot(runId))
    vm.onEvent(TemplateBuilderUiEvent.ItemRemoved(famId))
    advanceUntilIdle()
    items = (vm.uiState.value.loadState as UiLoadState.Success).data.items
    assertEquals(3, items.size)
    assertEquals(TemplateItemType.MUSCLE_SLOT, items[2].itemType)
    assertEquals(MajorMuscleGroup.CARDIO, items[2].slotMajorMuscle)
    assertEquals(1, items[2].targetSetCount)
    assertEquals("12:00", items[2].reactiveGoalMinText)
  }

  @Test
  fun estimatedTimeFormat_andValidationSummaryPriority_matchSpec() {
    assertEquals("0m", TemplateBuilderUiMapper.formatEstimatedTimeLabel(0))
    assertEquals("~59m", TemplateBuilderUiMapper.formatEstimatedTimeLabel(59))
    assertEquals("~01:00", TemplateBuilderUiMapper.formatEstimatedTimeLabel(60))
    assertEquals("~01:15", TemplateBuilderUiMapper.formatEstimatedTimeLabel(75))
    assertEquals("~02:05", TemplateBuilderUiMapper.formatEstimatedTimeLabel(125))

    val emptyBlank = TemplateBuilderUiMapper.mapContent(
      name = "",
      items = emptyList(),
      exercisesById = emptyMap(),
      defaultRestSeconds = 120,
      hasUnsavedChanges = false,
      isSubmitting = false,
    )
    assertEquals("Add at least 1 exercise or slot.", emptyBlank.validationErrorSummary)

    val invalidItemBlank = TemplateBuilderUiMapper.mapContent(
      name = "",
      items = listOf(
        EditableTemplateItem(
          localId = "i1",
          itemType = TemplateItemType.MUSCLE_SLOT,
          slotMajorMuscle = MajorMuscleGroup.CHEST,
          reactiveGoalMinText = "12",
          reactiveGoalMaxText = "8",
        ),
      ),
      exercisesById = emptyMap(),
      defaultRestSeconds = 120,
      hasUnsavedChanges = true,
      isSubmitting = false,
    )
    assertEquals("Min reps (12) cannot exceed max reps (8).", invalidItemBlank.validationErrorSummary)
  }
}
