package me.fru1t.gitgood.feature.workout.selector

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakeRecoveryStore
import me.fru1t.gitgood.core.testing.usecase.FakeMutateDraftUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseSelectorViewModelTest {

  private fun seedExerciseStore(): FakeExerciseStore {
    val pressFamily = SyntheticFixtures.exerciseFamily(id = "fam_press", name = "Presses")
    val rowFamily = SyntheticFixtures.exerciseFamily(id = "fam_row", name = "Rows")
    val (bench, benchV) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_bench",
      canonicalName = "Synthetic Barbell Bench",
      synonyms = listOf("Flat Chest Press"),
      movementVerb = MovementVerb.PRESS,
      equipmentType = EquipmentType.BARBELL,
      familyId = pressFamily.id,
      ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.CHEST to 1.0)),
    )
    val (dbRow, dbRowV) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_db_row",
      canonicalName = "Synthetic Dumbbell Row",
      synonyms = listOf("One Arm Row"),
      movementVerb = MovementVerb.ROW,
      equipmentType = EquipmentType.DUMBBELL,
      familyId = rowFamily.id,
      ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.BACK to 1.0)),
    )
    val (hiddenFly, hiddenFlyV) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_hidden_fly",
      canonicalName = "Synthetic Hidden Cable Fly",
      synonyms = listOf("Pec Deck"),
      movementVerb = MovementVerb.FLY,
      equipmentType = EquipmentType.CABLE,
      isHidden = true,
      familyId = pressFamily.id,
      ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.CHEST to 1.0)),
    )
    return FakeExerciseStore(
      initialExercises = listOf(bench, dbRow, hiddenFly),
      initialVersions = listOf(benchV, dbRowV, hiddenFlyV),
      initialFamilies = listOf(pressFamily, rowFamily),
    )
  }

  private fun createViewModel(
    mode: ExerciseSelectorMode = ExerciseSelectorMode.ACTIVE_WORKOUT,
    exerciseStore: FakeExerciseStore = seedExerciseStore(),
    mutateDraft: FakeMutateDraftUseCase = FakeMutateDraftUseCase(),
    recoveryStore: FakeRecoveryStore = FakeRecoveryStore(),
    savedStateHandle: SavedStateHandle = SavedStateHandle(mapOf("mode" to mode)),
    dispatcher: FakeDispatcherProvider = FakeDispatcherProvider(StandardTestDispatcher()),
  ): ExerciseSelectorViewModel = ExerciseSelectorViewModel(
    exerciseStore = exerciseStore,
    mutateDraftUseCase = mutateDraft,
    recoveryStore = recoveryStore,
    clockProvider = FakeClockProvider(),
    dispatchers = dispatcher,
    savedStateHandle = savedStateHandle,
  )

  @Test
  fun searchQueryDebounces100msAndSupportsSynonymsAndClearFilters() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    val vm = createViewModel(dispatcher = FakeDispatcherProvider(testDispatcher))
    advanceUntilIdle()

    val initialSuccess = vm.uiState.value.loadState as UiLoadState.Success
    assertEquals(2, initialSuccess.data.items.size)

    vm.onEvent(ExerciseSelectorUiEvent.SearchQueryChanged("One Arm"))
    advanceTimeBy(50)
    runCurrent()
    assertEquals(2, (vm.uiState.value.loadState as UiLoadState.Success).data.items.size)

    advanceTimeBy(50)
    runCurrent()
    val filtered = (vm.uiState.value.loadState as UiLoadState.Success).data.items
    assertEquals(1, filtered.size)
    assertEquals("ex_db_row", filtered.single().exerciseId)

    vm.onEvent(ExerciseSelectorUiEvent.ClearFiltersClicked)
    advanceUntilIdle()
    assertEquals("", vm.uiState.value.searchQuery)
    assertEquals(2, (vm.uiState.value.loadState as UiLoadState.Success).data.items.size)
  }

  @Test
  fun hiddenMatchesOnlyEmptyStateDisplaysCountAndOneTapShowHiddenRevealsRows() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    val vm = createViewModel(dispatcher = FakeDispatcherProvider(testDispatcher))
    advanceUntilIdle()

    vm.onEvent(ExerciseSelectorUiEvent.SearchQueryChanged("Pec Deck"))
    advanceTimeBy(100)
    runCurrent()

    val emptyState = vm.uiState.value.loadState as UiLoadState.Empty
    assertEquals(1, vm.uiState.value.hiddenMatchCount)
    assertTrue(emptyState.message.contains("1 hidden match"))
    assertEquals("Show Hidden (1)", emptyState.actionLabel)

    vm.onEvent(ExerciseSelectorUiEvent.ShowHiddenToggled)
    advanceUntilIdle()

    assertTrue(vm.uiState.value.showHidden)
    val revealed = (vm.uiState.value.loadState as UiLoadState.Success).data.items
    assertEquals(listOf("ex_hidden_fly"), revealed.map { it.exerciseId })
  }

  @Test
  fun structuredFiltersAndInjuryFlagWorkTogether() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    val recoveryStore = FakeRecoveryStore(
      initialWindows = listOf(
        SyntheticFixtures.recoveryWindow(
          type = RecoveryWindowType.INJURY,
          targetMuscleIds = setOf(MajorMuscleGroup.CHEST),
        ),
      ),
    )
    val vm = createViewModel(
      recoveryStore = recoveryStore,
      dispatcher = FakeDispatcherProvider(testDispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(ExerciseSelectorUiEvent.MuscleFilterToggled(MajorMuscleGroup.CHEST))
    vm.onEvent(ExerciseSelectorUiEvent.MovementVerbFilterToggled(MovementVerb.PRESS))
    vm.onEvent(ExerciseSelectorUiEvent.EquipmentFilterToggled(EquipmentType.BARBELL))
    advanceUntilIdle()

    val items = (vm.uiState.value.loadState as UiLoadState.Success).data.items
    assertEquals(1, items.size)
    assertEquals("ex_bench", items.single().exerciseId)
    assertTrue(items.single().hasActiveInjury)
  }

  @Test
  fun rowOverflowTogglesHiddenAndJumpsToEditor() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    val vm = createViewModel(dispatcher = FakeDispatcherProvider(testDispatcher))

    vm.effects.test {
      advanceUntilIdle()

      vm.onEvent(ExerciseSelectorUiEvent.ToggleHiddenClicked("ex_bench", currentlyHidden = false))
      advanceUntilIdle()
      val itemsAfterHide = (vm.uiState.value.loadState as UiLoadState.Success).data.items
      assertEquals(listOf("ex_db_row"), itemsAfterHide.map { it.exerciseId })

      vm.onEvent(ExerciseSelectorUiEvent.EditExerciseClicked("ex_db_row"))
      assertEquals(
        ExerciseSelectorUiEffect.Navigate(
          NavRoute.ExerciseEditor(exerciseId = "ex_db_row", isMidWorkout = true),
        ),
        awaitItem(),
      )
    }
  }

  @Test
  fun addNewExerciseSeedsQueryAndMuscleAndHandlesCreatedResult() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    val mutateDraft = FakeMutateDraftUseCase()
    val savedState = SavedStateHandle(mapOf("mode" to ExerciseSelectorMode.ACTIVE_WORKOUT))
    val vm = createViewModel(
      mutateDraft = mutateDraft,
      savedStateHandle = savedState,
      dispatcher = FakeDispatcherProvider(testDispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      vm.onEvent(ExerciseSelectorUiEvent.SearchQueryChanged("Landmine Press"))
      vm.onEvent(ExerciseSelectorUiEvent.MuscleFilterToggled(MajorMuscleGroup.SHOULDERS))
      advanceUntilIdle()

      vm.onEvent(ExerciseSelectorUiEvent.AddNewExerciseClicked)
      assertEquals(
        ExerciseSelectorUiEffect.Navigate(
          NavRoute.ExerciseEditor(
            exerciseId = null,
            seedName = "Landmine Press",
            seedMuscleId = MajorMuscleGroup.SHOULDERS,
            isMidWorkout = true,
          ),
        ),
        awaitItem(),
      )

      savedState[NavResultKeys.RESULT_CREATED_EXERCISE_ID] = "ex_new_landmine"
      advanceUntilIdle()

      assertNull(savedState.get<String>(NavResultKeys.RESULT_CREATED_EXERCISE_ID))
      assertEquals(listOf("addExerciseSection(ex_new_landmine)"), mutateDraft.recordedCalls)
      assertEquals(
        ExerciseSelectorUiEffect.AddedToActiveWorkout(
          exerciseId = "ex_new_landmine",
          draftExerciseId = "sec_new_1",
        ),
        awaitItem(),
      )
    }
  }

  @Test
  fun initialMuscleFilterPreFiltersCatalogToPlaceholderMuscle() = runTest {
    val vm = createViewModel(
      mode = ExerciseSelectorMode.RETRO_LOGGER,
      savedStateHandle = SavedStateHandle(mapOf("mode" to ExerciseSelectorMode.RETRO_LOGGER, "initialMuscleFilter" to MajorMuscleGroup.BACK)),
      dispatcher = FakeDispatcherProvider(StandardTestDispatcher(testScheduler)),
    )
    advanceUntilIdle()
    assertEquals(MajorMuscleGroup.BACK, vm.uiState.value.selectedMuscle)
    assertNull(vm.uiState.value.lockedMuscle)
    val items = (vm.uiState.value.loadState as UiLoadState.Success).data.items
    assertEquals(listOf("ex_db_row"), items.map { it.exerciseId })
  }

  @Test
  fun lockedMuscleFilterLocksMuscleRowAndPreservesFilterOnClear() = runTest {
    val vm = createViewModel(
      mode = ExerciseSelectorMode.RETRO_LOGGER,
      savedStateHandle = SavedStateHandle(
        mapOf("mode" to ExerciseSelectorMode.RETRO_LOGGER, "initialMuscleFilter" to MajorMuscleGroup.CHEST, "lockMuscleFilter" to true),
      ),
      dispatcher = FakeDispatcherProvider(StandardTestDispatcher(testScheduler)),
    )
    advanceUntilIdle()
    assertEquals(MajorMuscleGroup.CHEST, vm.uiState.value.lockedMuscle)
    assertTrue(vm.uiState.value.isMuscleLocked)
    assertFalse(vm.uiState.value.hasActiveFilters)

    vm.onEvent(ExerciseSelectorUiEvent.MuscleFilterToggled(MajorMuscleGroup.BACK))
    advanceUntilIdle()
    assertEquals(MajorMuscleGroup.CHEST, vm.uiState.value.selectedMuscle)

    vm.onEvent(ExerciseSelectorUiEvent.MovementVerbFilterToggled(MovementVerb.PRESS))
    assertTrue(vm.uiState.value.hasActiveFilters)
    vm.onEvent(ExerciseSelectorUiEvent.ClearFiltersClicked)
    advanceUntilIdle()
    assertEquals(MajorMuscleGroup.CHEST, vm.uiState.value.selectedMuscle)
    assertNull(vm.uiState.value.selectedVerb)
    assertFalse(vm.uiState.value.hasActiveFilters)
  }

  @Test
  fun catalogGroupsRowsIntoFamiliesWithMuscleMatchAndToggleExpansion() = runTest {
    val vm = createViewModel(dispatcher = FakeDispatcherProvider(StandardTestDispatcher(testScheduler)))
    advanceUntilIdle()
    vm.onEvent(ExerciseSelectorUiEvent.MuscleFilterToggled(MajorMuscleGroup.CHEST))
    advanceUntilIdle()

    val pressFamily = (vm.uiState.value.loadState as UiLoadState.Success).data.families.single()
    assertEquals("fam_press", pressFamily.familyId)
    assertTrue(pressFamily.isMuscleMatch)

    vm.onEvent(ExerciseSelectorUiEvent.FamilyToggled("fam_press"))
    assertTrue("fam_press" in vm.uiState.value.expandedFamilyIds)
    vm.onEvent(ExerciseSelectorUiEvent.FamilyToggled("fam_press"))
    assertFalse("fam_press" in vm.uiState.value.expandedFamilyIds)
  }
}
