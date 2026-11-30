package me.fru1t.gitgood.feature.library.list

import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.library.ConsolidationAction
import me.fru1t.gitgood.core.contracts.library.ConsolidationSuggestion
import me.fru1t.gitgood.core.contracts.library.MergePreview
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.usecase.FakeManageExerciseUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseLibraryViewModelTest {

  private fun createSampleStore(): FakeExerciseStore {
    val fam1 = SyntheticFixtures.exerciseFamily(id = "fam_1", name = "Pressing", reactiveDimension = ReactiveDimension.REPS)
    val fam2 = SyntheticFixtures.exerciseFamily(id = "fam_2", name = "Timed Holds", reactiveDimension = ReactiveDimension.DURATION)
    val (ex1, v1) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_bench",
      canonicalName = "Synthetic Barbell Bench",
      familyId = "fam_1",
      movementVerb = MovementVerb.PRESS,
      equipmentType = EquipmentType.BARBELL,
      isHidden = false,
    )
    val (ex2, v2) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_hidden_fly",
      canonicalName = "Synthetic Hidden Cable Fly",
      familyId = "fam_1",
      movementVerb = MovementVerb.FLY,
      equipmentType = EquipmentType.CABLE,
      isHidden = true,
    )
    val (ex3, v3) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_plank",
      canonicalName = "Synthetic Plank Hold",
      familyId = "fam_2",
      movementVerb = MovementVerb.CONDITIONING,
      equipmentType = EquipmentType.BODYWEIGHT,
      isHidden = false,
    )
    return FakeExerciseStore(
      initialExercises = listOf(ex1, ex2, ex3),
      initialVersions = listOf(v1, v2, v3),
      initialFamilies = listOf(fam1, fam2),
      initialPresets = listOf(SyntheticFixtures.stationPreset()),
    ).apply {
      setCommitUsageCounts(
        byExerciseId = mapOf("ex_bench" to 3),
        templateRefs = mapOf("ex_plank" to listOf("tpl_1")),
      )
    }
  }

  private fun createVm(
    store: FakeExerciseStore,
    useCase: FakeManageExerciseUseCase = FakeManageExerciseUseCase(),
    dispatcher: TestDispatcher,
  ) = ExerciseLibraryViewModel(
    exerciseStore = store,
    manageExerciseUseCase = useCase,
    dispatchers = FakeDispatcherProvider(dispatcher),
  )

  @Test
  fun twoPathDiscovery_debouncesSearchAndCountsHiddenMatches() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val store = createSampleStore()
    val vm = createVm(store, dispatcher = dispatcher)
    advanceUntilIdle()

    val initialRows = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(2, initialRows.size)

    vm.onEvent(ExerciseLibraryUiEvent.SearchQueryChanged("Hidden Cable"))
    advanceTimeBy(50L)
    assertEquals(2, (vm.uiState.value.loadState as UiLoadState.Success).data.size)

    advanceTimeBy(60L)
    advanceUntilIdle()
    assertTrue(vm.uiState.value.loadState is UiLoadState.Empty)
    assertEquals(1, vm.uiState.value.hiddenMatchCount)

    vm.onEvent(ExerciseLibraryUiEvent.ShowHiddenToggled)
    advanceUntilIdle()
    val revealed = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(listOf("ex_hidden_fly"), revealed.map { it.id })
  }

  @Test
  fun bulkVisibilityAndConsolidationActions_delegateToStoreAndUseCase() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val store = createSampleStore()
    val useCase = FakeManageExerciseUseCase().apply {
      suggestionsFlow.value = listOf(
        ConsolidationSuggestion(
          exerciseId = "ex_hidden_fly",
          currentName = "Synthetic Hidden Cable Fly",
          suggestedCanonicalName = "Cable Chest Fly",
          familyId = "fam_1",
          reason = "Matches family canonical naming",
        ),
      )
    }
    val vm = createVm(store, useCase, dispatcher)
    advanceUntilIdle()

    vm.onEvent(ExerciseLibraryUiEvent.ToggleBulkMode)
    vm.onEvent(ExerciseLibraryUiEvent.ToggleSelectExercise("ex_bench"))
    vm.onEvent(ExerciseLibraryUiEvent.BulkHideSelectedClicked)
    advanceUntilIdle()

    assertTrue(store.getExerciseWithVersions("ex_bench")!!.exercise.isHidden)
    assertFalse(vm.uiState.value.isBulkMode)

    vm.onEvent(ExerciseLibraryUiEvent.ConsolidationBatchRenameFamilyClicked("fam_1"))
    advanceUntilIdle()
    assertTrue(
      useCase.recordedConsolidations.contains(
        ConsolidationAction.BatchRenameFamily(
          familyId = "fam_1",
          renamesByExerciseId = mapOf("ex_hidden_fly" to "Cable Chest Fly"),
        ),
      ),
    )
  }

  @Test
  fun mergeModal_blocksIncompatibleReactiveAndShowsAnchorResetWarning() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val store = createSampleStore()
    val useCase = FakeManageExerciseUseCase()
    val vm = createVm(store, useCase, dispatcher)
    advanceUntilIdle()

    vm.onEvent(ExerciseLibraryUiEvent.OpenMergeModal("ex_bench"))
    useCase.nextMergePreview = MergePreview(
      sourceExerciseId = "ex_bench",
      sourceName = "Synthetic Barbell Bench",
      targetExerciseId = "ex_plank",
      targetName = "Synthetic Plank Hold",
      historicalSetCount = 12,
      affectedTemplateCount = 1,
      reactiveCompatible = false,
      anchorUnitClassCompatible = false,
      calibrationResetWarning = false,
      blockingReason = "Incompatible reactive metrics: REPS vs DURATION",
    )
    vm.onEvent(ExerciseLibraryUiEvent.MergeTargetSelected("ex_plank"))
    advanceUntilIdle()

    vm.onEvent(ExerciseLibraryUiEvent.ConfirmMergeClicked)
    advanceUntilIdle()
    assertTrue(useCase.recordedMerges.isEmpty())

    useCase.nextMergePreview = MergePreview(
      sourceExerciseId = "ex_bench",
      sourceName = "Synthetic Barbell Bench",
      targetExerciseId = "ex_hidden_fly",
      targetName = "Synthetic Hidden Cable Fly",
      historicalSetCount = 12,
      affectedTemplateCount = 0,
      reactiveCompatible = true,
      anchorUnitClassCompatible = false,
      calibrationResetWarning = true,
      blockingReason = null,
    )
    vm.onEvent(ExerciseLibraryUiEvent.MergeTargetSelected("ex_hidden_fly"))
    advanceUntilIdle()
    assertTrue(vm.uiState.value.mergeModal?.preview?.calibrationResetWarning == true)

    vm.onEvent(ExerciseLibraryUiEvent.ConfirmMergeClicked)
    advanceUntilIdle()
    assertEquals(listOf("ex_bench" to "ex_hidden_fly"), useCase.recordedMerges)
    assertNull(vm.uiState.value.mergeModal)
  }

  @Test
  fun deleteGuardrails_blockCommittedExerciseAndRequireTemplateReplacement() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val store = createSampleStore()
    val useCase = FakeManageExerciseUseCase()
    val vm = createVm(store, useCase, dispatcher)
    advanceUntilIdle()

    vm.onEvent(ExerciseLibraryUiEvent.RequestDeleteExercise("ex_bench"))
    assertTrue(vm.uiState.value.deleteModal is DeleteModalState.BlockedHasCommits)
    vm.onEvent(ExerciseLibraryUiEvent.DeleteBlockedHideClicked("ex_bench"))
    advanceUntilIdle()
    assertTrue(store.getExerciseWithVersions("ex_bench")!!.exercise.isHidden)

    vm.onEvent(ExerciseLibraryUiEvent.RequestDeleteExercise("ex_plank"))
    val replaceModal = vm.uiState.value.deleteModal as? DeleteModalState.NeedsTemplateReplacement
    assertNotNull(replaceModal)
    vm.onEvent(ExerciseLibraryUiEvent.ConfirmDeleteClicked)
    advanceUntilIdle()
    assertTrue(useCase.recordedDeletes.isEmpty())

    vm.onEvent(ExerciseLibraryUiEvent.DeleteReplacementSelected("ex_bench"))
    vm.onEvent(ExerciseLibraryUiEvent.ConfirmDeleteClicked)
    advanceUntilIdle()
    assertEquals(listOf("ex_plank" to "ex_bench"), useCase.recordedDeletes)

    // Backend commit guardrail fallback if list count was stale
    vm.onEvent(ExerciseLibraryUiEvent.ShowHiddenToggled)
    advanceUntilIdle()
    useCase.nextUnitResult = AppResult.Err(AppError.InvariantBlocked("EXERCISE_HAS_COMMITS", "Has commits"))
    vm.onEvent(ExerciseLibraryUiEvent.RequestDeleteExercise("ex_hidden_fly"))
    assertTrue(vm.uiState.value.deleteModal is DeleteModalState.ConfirmImmediate)
    vm.onEvent(ExerciseLibraryUiEvent.ConfirmDeleteClicked)
    advanceUntilIdle()
    assertTrue(vm.uiState.value.deleteModal is DeleteModalState.BlockedHasCommits)
  }

  @Test
  fun navigationEffects_emitStationPresetsAndSeededEditor() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val store = createSampleStore()
    val vm = createVm(store, dispatcher = dispatcher)
    advanceUntilIdle()

    vm.effects.test {
      vm.onEvent(ExerciseLibraryUiEvent.ManageStationPresetsClicked)
      assertEquals(
        ExerciseLibraryUiEffect.Navigate(NavRoute.StationPresetSheet(mode = StationSheetMode.LIBRARY_MANAGE)),
        awaitItem(),
      )

      vm.onEvent(ExerciseLibraryUiEvent.MuscleFilterToggled(MajorMuscleGroup.CHEST))
      vm.onEvent(ExerciseLibraryUiEvent.SearchQueryChanged("Incline"))
      vm.onEvent(ExerciseLibraryUiEvent.CreateExerciseClicked)
      assertEquals(
        ExerciseLibraryUiEffect.Navigate(
          NavRoute.ExerciseEditor(
            exerciseId = null,
            seedName = "Incline",
            seedMuscleId = MajorMuscleGroup.CHEST,
            isMidWorkout = false,
          ),
        ),
        awaitItem(),
      )
    }
  }
}
