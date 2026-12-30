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
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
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
    val famChest = SyntheticFixtures.exerciseFamily("fam_press_1", "Bench Press", MajorMuscleGroup.CHEST, ReactiveDimension.REPS)
    val famCardio = SyntheticFixtures.exerciseFamily("fam_cardio_run", "Treadmill Run", MajorMuscleGroup.CARDIO, ReactiveDimension.DURATION)
    val (ex1, ver1) = SyntheticFixtures.exerciseWithVersion("ex_press_1", canonicalName = "Synthetic Barbell Bench Press", familyId = "fam_press_1")
    val (ex2, ver2) = SyntheticFixtures.exerciseWithVersion("ex_hidden_2", canonicalName = "Synthetic Hidden Fly", familyId = "fam_press_1", isHidden = true)
    val (exCardio, verCardio) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_run_1",
      canonicalName = "Synthetic Treadmill Run",
      familyId = "fam_cardio_run",
      ratios = MajorSubregionRatios(majorWeights = mapOf(MajorMuscleGroup.CARDIO to 1.0)),
      profile = MeasurementProfile.P06,
    )
    return FakeExerciseStore(listOf(ex1, ex2, exCardio), listOf(ver1, ver2, verCardio), listOf(famChest, famCardio))
  }

  @Test
  fun navResultsForExactExerciseMuscleSlotAndFamilySlot_updateLivePreviewAndSave() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val savedStateHandle = SavedStateHandle()
    val manage = FakeManageBranchCycleUseCase().apply { nextIdResult = AppResult.Ok("tpl_new_99") }
    val vm = createViewModel(
      manageUseCase = manage,
      savedStateHandle = savedStateHandle,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      val initial = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertFalse(initial.isSaveEnabled)
      assertEquals("Workout name is required.", initial.nameError)
      assertEquals("0m", initial.estimatedTimeLabel)
      assertEquals("00:00", initial.totalRestTimeLabel)
      assertFalse(initial.hasRotationContext)
      assertNull(initial.rotationBalancePreview)

      vm.onEvent(TemplateBuilderUiEvent.AddExerciseOrSlotClicked)
      assertEquals(
        TemplateBuilderUiEffect.Navigate(NavRoute.ExerciseSelector(mode = ExerciseSelectorMode.TEMPLATE_BUILDER)),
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

      savedStateHandle[NavResultKeys.RESULT_SELECTED_FAMILY_SLOT] = "fam_cardio_run"
      advanceUntilIdle()
      assertNull(savedStateHandle.get<String>(NavResultKeys.RESULT_SELECTED_FAMILY_SLOT))

      vm.onEvent(TemplateBuilderUiEvent.NameChanged("Push + Back + Cardio"))
      var content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals(3, content.items.size)
      assertEquals(TemplateItemType.EXACT_EXERCISE, content.items[0].itemType)
      assertEquals(TemplateItemType.MUSCLE_SLOT, content.items[1].itemType)
      assertEquals(TemplateItemType.FAMILY_SLOT, content.items[2].itemType)
      assertEquals("fam_cardio_run", content.items[2].slotFamilyId)
      assertTrue(content.items[2].isSteadyStateCardio)
      assertEquals("12:00", content.items[2].reactiveGoalMinText)
      assertTrue(content.targetedMuscles.contains(MajorMuscleGroup.CHEST))
      assertTrue(content.targetedMuscles.contains(MajorMuscleGroup.BACK))
      assertTrue(content.targetedMuscles.contains(MajorMuscleGroup.CARDIO))
      assertTrue(content.estimatedDurationMinutes >= 20)
      assertTrue(content.estimatedTotalRestSeconds > 0)

      val cardioLocalId = content.items[2].localId
      vm.onEvent(TemplateBuilderUiEvent.ItemTargetZoneChanged(cardioLocalId, CardioZone.ZONE_2))
      vm.onEvent(TemplateBuilderUiEvent.ItemReactiveMinChanged(cardioLocalId, "15:00"))
      vm.onEvent(TemplateBuilderUiEvent.ItemReactiveMaxChanged(cardioLocalId, "20:00"))
      advanceUntilIdle()
      content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals(CardioZone.ZONE_2, content.items[2].targetZone)
      assertTrue(content.isSaveEnabled)

      vm.onEvent(TemplateBuilderUiEvent.SaveClicked)
      advanceUntilIdle()
      assertTrue(manage.recordedCalls.contains("saveTemplate(Push + Back + Cardio)"))
      assertEquals(TemplateBuilderUiEffect.TemplateSaved("tpl_new_99"), awaitItem())
    }
  }

  @Test
  fun quickAddReplaceMuscleSlotSetRowDeleteAndAddSet_mutateDeterministically() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val savedStateHandle = SavedStateHandle()
    val vm = createViewModel(
      savedStateHandle = savedStateHandle,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      vm.onEvent(TemplateBuilderUiEvent.QuickAddMuscleSlot(MajorMuscleGroup.CHEST))
      advanceUntilIdle()

      var content = (vm.uiState.value.loadState as UiLoadState.Success).data
      val slotId = content.items.single().localId
      assertEquals(TemplateItemType.MUSCLE_SLOT, content.items.single().itemType)

      vm.onEvent(TemplateBuilderUiEvent.ReplaceMuscleSlotClicked(slotId))
      assertEquals(
        TemplateBuilderUiEffect.Navigate(
          NavRoute.ExerciseSelector(
            mode = ExerciseSelectorMode.RETRO_LOGGER,
            initialMuscleFilter = MajorMuscleGroup.CHEST,
            lockMuscleFilter = true,
          ),
        ),
        awaitItem(),
      )

      savedStateHandle[NavResultKeys.RESULT_SELECTED_EXERCISE_ID] = "ex_press_1"
      advanceUntilIdle()
      content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals(TemplateItemType.EXACT_EXERCISE, content.items.single().itemType)
      assertEquals("ex_press_1", content.items.single().exerciseId)
      assertEquals(slotId, content.items.single().localId)

      vm.onEvent(TemplateBuilderUiEvent.ItemWarmupCountChanged(slotId, 1))
      vm.onEvent(TemplateBuilderUiEvent.ItemAddSetClicked(slotId))
      advanceUntilIdle()
      content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals(4, content.items.single().targetSetCount)
      assertEquals(1, content.items.single().warmupSetCount)
      assertEquals(5, content.items.single().plannedSetRows.size)

      vm.onEvent(TemplateBuilderUiEvent.ItemSetRowDeleted(slotId, 0))
      advanceUntilIdle()
      content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals(4, content.items.single().targetSetCount)
      assertEquals(0, content.items.single().warmupSetCount)

      repeat(4) { vm.onEvent(TemplateBuilderUiEvent.ItemSetRowDeleted(slotId, 0)) }
      advanceUntilIdle()
      content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertTrue(content.items.isEmpty())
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
    advanceUntilIdle()

    val invalid = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertFalse(invalid.isSaveEnabled)
    assertNotNull(invalid.items.first().reactiveRangeError)
    assertTrue(invalid.items.first().reactiveRangeError!!.contains("cannot exceed"))

    vm.onEvent(TemplateBuilderUiEvent.SaveClicked)
    advanceUntilIdle()
    assertFalse(manage.recordedCalls.any { it.startsWith("saveTemplate") })
    assertNotNull(vm.uiState.value.actionError)
  }

  @Test
  fun blankNameWithItems_enablesSaveAndOpensSettingsDrawerOnSave_plusCardioToggleAndReorder() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val manage = FakeManageBranchCycleUseCase()
    val vm = createViewModel(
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
    val vm = createViewModel(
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
    val vm = createViewModel(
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
