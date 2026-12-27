package me.fru1t.gitgood.feature.history.importwizard

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.ExerciseMatchCandidate
import me.fru1t.gitgood.core.contracts.history.ImportDisambiguationKind
import me.fru1t.gitgood.core.contracts.history.ImportExerciseMapping
import me.fru1t.gitgood.core.contracts.history.MatchConfidence
import me.fru1t.gitgood.core.testing.usecase.FakeImportFitNotesUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FitNotesImportWizardDisambiguationTest {

  private fun currentContent(vm: FitNotesImportWizardViewModel): FitNotesImportWizardContent =
    (vm.uiState.value.loadState as UiLoadState.Success).data

  @Test
  fun step2_counterweightSignInversion_prechecksAndPropagatesToImportPlan() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val assistedCandidate = ExerciseMatchCandidate(
      importedName = "Assisted Pull-Up Machine",
      importedCategory = "Back",
      matchedExerciseId = "ex_press_1",
      matchedCanonicalName = "Synthetic Barbell Bench Press",
      confidence = MatchConfidence.SYNONYM,
      disambiguationKind = ImportDisambiguationKind.COUNTERWEIGHT_ASSISTED_BW,
      suggestedInvertWeightSign = true,
      occurrenceCount = 4,
    )
    val useCase = FakeImportFitNotesUseCase().apply {
      nextInspectResult = AppResult.Ok(
        FitNotesImportWizardTestFixtures.buildSyntheticPreview(
          candidates = listOf(assistedCandidate),
        ),
      )
    }
    val (vm, _) = FitNotesImportWizardTestFixtures.createHarness(importUseCase = useCase, dispatcher = dispatcher)
    vm.onEvent(
      FitNotesImportWizardUiEvent.OnFileUriSelected(FilePickerTarget.SQLITE_BACKUP, "content://syn/bw.fitnotes"),
    )
    advanceUntilIdle()
    vm.onEvent(FitNotesImportWizardUiEvent.NextStepClicked)

    val rowInitial = currentContent(vm).mappingRows.single()
    assertTrue(rowInitial.invertWeightSign)

    vm.onEvent(FitNotesImportWizardUiEvent.ToggleInvertWeightSign("Assisted Pull-Up Machine"))
    assertFalse(currentContent(vm).mappingRows.single().invertWeightSign)

    vm.onEvent(FitNotesImportWizardUiEvent.ToggleInvertWeightSign("Assisted Pull-Up Machine"))
    assertTrue(currentContent(vm).mappingRows.single().invertWeightSign)

    vm.onEvent(FitNotesImportWizardUiEvent.NextStepClicked)
    vm.onEvent(FitNotesImportWizardUiEvent.StartImportClicked)
    advanceUntilIdle()

    val plan = useCase.recordedPlans.single()
    assertEquals(
      ImportExerciseMapping.MapToExisting("ex_press_1", invertWeightSign = true),
      plan.exerciseMappings["Assisted Pull-Up Machine"],
    )
  }
}
