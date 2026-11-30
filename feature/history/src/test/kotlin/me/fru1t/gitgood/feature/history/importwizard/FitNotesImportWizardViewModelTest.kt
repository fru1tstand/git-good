package me.fru1t.gitgood.feature.history.importwizard

import app.cash.turbine.test
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.FitNotesSource
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.contracts.history.ImportExerciseMapping
import me.fru1t.gitgood.core.contracts.history.ImportFitNotesUseCase
import me.fru1t.gitgood.core.contracts.history.ImportPlan
import me.fru1t.gitgood.core.contracts.history.ImportPreview
import me.fru1t.gitgood.core.contracts.history.ImportProgress
import me.fru1t.gitgood.core.contracts.history.ImportStage
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.testing.usecase.FakeImportFitNotesUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FitNotesImportWizardViewModelTest {

  private fun currentContent(vm: FitNotesImportWizardViewModel): FitNotesImportWizardContent =
    (vm.uiState.value.loadState as UiLoadState.Success).data

  @Test
  fun step1_diagnosticsAndCorruptErrorGuardBlockNext() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val useCase = FakeImportFitNotesUseCase().apply {
      nextInspectResult = AppResult.Ok(FitNotesImportWizardTestFixtures.buildSyntheticPreview())
    }
    val (vm, _) = FitNotesImportWizardTestFixtures.createHarness(importUseCase = useCase, dispatcher = dispatcher)
    advanceUntilIdle()

    vm.effects.test {
      vm.onEvent(FitNotesImportWizardUiEvent.PickFileClicked(FilePickerTarget.SQLITE_BACKUP))
      assertEquals(FitNotesImportWizardUiEffect.LaunchFilePicker(FilePickerTarget.SQLITE_BACKUP), awaitItem())
      cancelAndIgnoreRemainingEvents()
    }

    vm.onEvent(
      FitNotesImportWizardUiEvent.OnFileUriSelected(
        FilePickerTarget.SQLITE_BACKUP,
        "content://synthetic/backup.fitnotes",
      ),
    )
    advanceUntilIdle()

    val okState = currentContent(vm)
    assertEquals(3, okState.preview?.ignoredNonBodyweightRowsCount)
    assertTrue(okState.canAdvanceStep1)

    useCase.nextInspectResult = AppResult.Err(AppError.StorageCorrupt("Missing training_log table"))
    vm.onEvent(FitNotesImportWizardUiEvent.SelectFormat(FitNotesSourceFormat.FITNOTES_CSV))
    vm.onEvent(
      FitNotesImportWizardUiEvent.OnFileUriSelected(
        FilePickerTarget.WORKOUT_CSV,
        "content://synthetic/bad.csv",
      ),
    )
    advanceUntilIdle()

    val errState = currentContent(vm)
    assertFalse(errState.canAdvanceStep1)
    assertTrue(errState.inspectError?.contains("Missing training_log table") == true)
    assertNull(errState.preview)

    vm.onEvent(FitNotesImportWizardUiEvent.NextStepClicked)
    assertEquals(WizardStep.STEP_1_SOURCE, currentContent(vm).step)
  }

  @Test
  fun step2_blocksUnmapped_andHandlesView10View29ConsolidationAndSkip() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val useCase = FakeImportFitNotesUseCase().apply {
      nextInspectResult = AppResult.Ok(FitNotesImportWizardTestFixtures.buildSyntheticPreview())
    }
    val (vm, savedStateHandle) =
      FitNotesImportWizardTestFixtures.createHarness(importUseCase = useCase, dispatcher = dispatcher)
    vm.onEvent(
      FitNotesImportWizardUiEvent.OnFileUriSelected(FilePickerTarget.SQLITE_BACKUP, "content://syn/a.fitnotes"),
    )
    advanceUntilIdle()

    vm.onEvent(FitNotesImportWizardUiEvent.NextStepClicked)
    assertEquals(WizardStep.STEP_2_MAPPING, currentContent(vm).step)
    assertEquals(1, currentContent(vm).unmappedCount)
    assertFalse(currentContent(vm).canAdvanceStep2)

    vm.onEvent(FitNotesImportWizardUiEvent.NextStepClicked)
    assertEquals(WizardStep.STEP_2_MAPPING, currentContent(vm).step)

    vm.effects.test {
      vm.onEvent(FitNotesImportWizardUiEvent.MapToExistingClicked("Synthetic Incline DB"))
      assertEquals(
        FitNotesImportWizardUiEffect.Navigate(NavRoute.ExerciseSelector(ExerciseSelectorMode.FITNOTES_MAP)),
        awaitItem(),
      )
      cancelAndIgnoreRemainingEvents()
    }
    savedStateHandle[NavResultKeys.RESULT_SELECTED_EXERCISE_ID] = "ex_custom_1"
    advanceUntilIdle()

    assertEquals(0, currentContent(vm).unmappedCount)
    assertTrue(currentContent(vm).canAdvanceStep2)
    val mappedRow = currentContent(vm).mappingRows.first { it.importedName == "Synthetic Incline DB" }
    assertEquals(MappingResolution.Mapped("ex_custom_1", "Synthetic Incline Press"), mappedRow.resolution)

    vm.effects.test {
      vm.onEvent(FitNotesImportWizardUiEvent.CreateNewExerciseClicked("Synthetic Incline DB"))
      assertEquals(
        FitNotesImportWizardUiEffect.Navigate(
          NavRoute.ExerciseEditor(
            exerciseId = null,
            seedName = "Synthetic Incline DB",
            seedMuscleId = MajorMuscleGroup.CHEST,
            isMidWorkout = false,
          ),
        ),
        awaitItem(),
      )
      cancelAndIgnoreRemainingEvents()
    }
    savedStateHandle[NavResultKeys.RESULT_CREATED_EXERCISE_ID] = "ex_press_1"
    advanceUntilIdle()
    val afterCreate = currentContent(vm).mappingRows.first { it.importedName == "Synthetic Incline DB" }
    assertEquals(MappingResolution.Mapped("ex_press_1", "Synthetic Barbell Bench Press"), afterCreate.resolution)

    vm.onEvent(FitNotesImportWizardUiEvent.AcceptAllConsolidations)
    advanceUntilIdle()
    assertEquals(0, currentContent(vm).pendingConsolidationCount)

    vm.onEvent(FitNotesImportWizardUiEvent.ToggleSkipExercise("Synthetic Incline DB"))
    advanceUntilIdle()
    val skipped = currentContent(vm).mappingRows.first { it.importedName == "Synthetic Incline DB" }
    assertEquals(MappingResolution.Skipped, skipped.resolution)

    vm.onEvent(FitNotesImportWizardUiEvent.NextStepClicked)
    assertEquals(WizardStep.STEP_3_REVIEW, currentContent(vm).step)
    assertEquals(1, currentContent(vm).dedupSummary.skippedExercisesCount)
  }

  @Test
  fun step3_100PercentDuplicates_disablesStartImport() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val useCase = FakeImportFitNotesUseCase().apply {
      nextInspectResult = AppResult.Ok(
        FitNotesImportWizardTestFixtures.buildSyntheticPreview(
          duplicateSetsCount = 4,
          totalSets = 4,
          totalBodyweightRows = 0,
          candidates = FitNotesImportWizardTestFixtures.defaultCandidates().take(1),
        ),
      )
    }
    val (vm, _) = FitNotesImportWizardTestFixtures.createHarness(importUseCase = useCase, dispatcher = dispatcher)
    vm.onEvent(
      FitNotesImportWizardUiEvent.OnFileUriSelected(FilePickerTarget.SQLITE_BACKUP, "content://syn/dup.fitnotes"),
    )
    advanceUntilIdle()
    vm.onEvent(FitNotesImportWizardUiEvent.NextStepClicked)
    vm.onEvent(FitNotesImportWizardUiEvent.NextStepClicked)

    val step3 = currentContent(vm)
    assertEquals(WizardStep.STEP_3_REVIEW, step3.step)
    assertTrue(step3.dedupSummary.isAllDuplicates)
    assertFalse(step3.canStartImport)

    vm.onEvent(FitNotesImportWizardUiEvent.StartImportClicked)
    advanceUntilIdle()
    assertTrue(useCase.recordedPlans.isEmpty())
    assertEquals(WizardStep.STEP_3_REVIEW, currentContent(vm).step)
  }

  @Test
  fun step3_warmupToggles_andStep4SummaryCardAndDoneNavigation() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val useCase = FakeImportFitNotesUseCase().apply {
      nextInspectResult = AppResult.Ok(
        FitNotesImportWizardTestFixtures.buildSyntheticPreview(
          candidates = FitNotesImportWizardTestFixtures.defaultCandidates().take(2),
        ),
      )
    }
    val (vm, _) = FitNotesImportWizardTestFixtures.createHarness(importUseCase = useCase, dispatcher = dispatcher)
    vm.onEvent(
      FitNotesImportWizardUiEvent.OnFileUriSelected(FilePickerTarget.SQLITE_BACKUP, "content://syn/ok.fitnotes"),
    )
    advanceUntilIdle()
    vm.onEvent(FitNotesImportWizardUiEvent.NextStepClicked)
    vm.onEvent(FitNotesImportWizardUiEvent.NextStepClicked)

    vm.onEvent(FitNotesImportWizardUiEvent.SetAllWarmups(false))
    assertTrue(currentContent(vm).activeWarmupRows.none { it.isWarmup })

    vm.onEvent(FitNotesImportWizardUiEvent.SetExerciseWarmups("Synthetic Barbell Bench Press", true))
    vm.onEvent(FitNotesImportWizardUiEvent.ToggleWarmupRow("w_bench_2"))

    vm.onEvent(FitNotesImportWizardUiEvent.StartImportClicked)
    advanceUntilIdle()

    assertEquals(1, useCase.recordedPlans.size)
    val plan = useCase.recordedPlans.single()
    assertEquals(setOf("w_bench_1"), plan.warmupRowKeys)
    assertEquals(
      ImportExerciseMapping.MapToExisting("ex_press_1"),
      plan.exerciseMappings["Synthetic Barbell Bench Press"],
    )

    val step4 = currentContent(vm)
    assertEquals(WizardStep.STEP_4_EXECUTION, step4.step)
    assertFalse(step4.isImporting)
    assertNotNull(step4.summaryCard)

    vm.effects.test {
      vm.onEvent(FitNotesImportWizardUiEvent.DoneClicked)
      assertEquals(FitNotesImportWizardUiEffect.Navigate(NavRoute.WorkoutHistory()), awaitItem())
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun step4_cancelDuringReplay_cancelsCoroutineAndReturnsToReviewCleanly() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    var wasCancelled = false
    val preview = FitNotesImportWizardTestFixtures.buildSyntheticPreview(
      candidates = FitNotesImportWizardTestFixtures.defaultCandidates().take(1),
    )
    val cancellableUseCase = object : ImportFitNotesUseCase {
      override suspend fun inspect(source: FitNotesSource): AppResult<ImportPreview> =
        AppResult.Ok(preview)

      override fun runAtomicImport(plan: ImportPlan): Flow<ImportProgress> = flow {
        emit(ImportProgress(stage = ImportStage.PARSING))
        emit(ImportProgress(stage = ImportStage.REPLAYING, completedItems = 1, totalItems = 10))
        try {
          awaitCancellation()
        } catch (e: CancellationException) {
          wasCancelled = true
          throw e
        }
      }
    }

    val (vm, _) =
      FitNotesImportWizardTestFixtures.createHarness(importUseCase = cancellableUseCase, dispatcher = dispatcher)
    vm.onEvent(
      FitNotesImportWizardUiEvent.OnFileUriSelected(FilePickerTarget.SQLITE_BACKUP, "content://syn/cancel.fitnotes"),
    )
    advanceUntilIdle()
    vm.onEvent(FitNotesImportWizardUiEvent.NextStepClicked)
    vm.onEvent(FitNotesImportWizardUiEvent.NextStepClicked)

    vm.onEvent(FitNotesImportWizardUiEvent.StartImportClicked)
    runCurrent()

    val running = currentContent(vm)
    assertEquals(WizardStep.STEP_4_EXECUTION, running.step)
    assertTrue(running.isImporting)
    assertEquals(ImportStage.REPLAYING, running.importProgress?.stage)

    vm.onEvent(FitNotesImportWizardUiEvent.CancelActiveImportClicked)
    advanceUntilIdle()

    assertTrue(wasCancelled)
    val rolledBack = currentContent(vm)
    assertEquals(WizardStep.STEP_3_REVIEW, rolledBack.step)
    assertFalse(rolledBack.isImporting)
    assertTrue(rolledBack.cancelledRollbackMessage?.contains("rollback") == true)
    assertNull(rolledBack.summaryCard)
  }
}
