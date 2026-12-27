package me.fru1t.gitgood.feature.history.importwizard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.contracts.history.ImportDisambiguationKind
import me.fru1t.gitgood.core.contracts.history.ImportPreview
import me.fru1t.gitgood.core.contracts.history.ImportProgress
import me.fru1t.gitgood.core.contracts.history.ImportStage
import me.fru1t.gitgood.core.contracts.history.ImportSummaryCard
import me.fru1t.gitgood.core.contracts.history.MatchConfidence
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FitNotesImportWizardScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun step1_displaysDiagnosticsAndErrorBannerDisablesNext() {
    val events = mutableListOf<FitNotesImportWizardUiEvent>()
    val preview = ImportPreview(
      sourceFormat = FitNotesSourceFormat.FITNOTES_SQLITE,
      earliestLocalDate = LocalDate.of(2026, 1, 8),
      latestLocalDate = LocalDate.of(2026, 1, 10),
      totalExercises = 2,
      totalSets = 4,
      totalBodyweightRows = 2,
      ignoredNonBodyweightRowsCount = 5,
      timedSessionsCount = 1,
      commentsCount = 1,
      parsedBundle = SyntheticFixtures.fitNotesParsedBundle(),
    )

    var state by mutableStateOf(
      FitNotesImportWizardUiState(
        loadState = UiLoadState.Success(
          FitNotesImportWizardContent(
            step = WizardStep.STEP_1_SOURCE,
            sqliteUri = "content://synthetic/backup.fitnotes",
            preview = preview,
          ),
        ),
      ),
    )

    composeRule.setContent {
      FitNotesImportWizardScreen(state = state, onEvent = { events.add(it) })
    }

    composeRule.onNodeWithTag("fitnotes_step1_diagnostics_card").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("fitnotes_step1_ignored_tape_count").performScrollTo().assertTextContains("5", substring = true)
    composeRule.onNodeWithTag("fitnotes_step1_next_button").assertIsEnabled()

    state = FitNotesImportWizardUiState(
      loadState = UiLoadState.Success(
        FitNotesImportWizardContent(
          step = WizardStep.STEP_1_SOURCE,
          inspectError = "Corrupted SQLite file",
          preview = null,
        ),
      ),
    )
    composeRule.onNodeWithTag("fitnotes_step1_error_banner").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("fitnotes_step1_next_button").assertIsNotEnabled()
  }

  @Test
  fun step2_unmappedBlocksNext_andOverflowMenuParityWorks() {
    val events = mutableListOf<FitNotesImportWizardUiEvent>()
    val row = ExerciseMappingRowUi(
      importedName = "Synthetic Press",
      importedCategory = "Chest",
      confidence = MatchConfidence.UNMATCHED,
      consolidationSuggestedName = "Synthetic Barbell Bench Press",
      occurrenceCount = 3,
      resolution = MappingResolution.Unmapped,
    )

    val state = FitNotesImportWizardUiState(
      loadState = UiLoadState.Success(
        FitNotesImportWizardContent(
          step = WizardStep.STEP_2_MAPPING,
          mappingRows = listOf(row),
        ),
      ),
    )

    composeRule.setContent {
      FitNotesImportWizardScreen(state = state, onEvent = { events.add(it) })
    }

    composeRule.onNodeWithTag("fitnotes_step2_unmapped_banner").assertIsDisplayed()
    composeRule.onNodeWithTag("fitnotes_step2_next_button").assertIsNotEnabled()

    composeRule.onNodeWithTag("fitnotes_mapping_0_overflow_trigger").performClick()
    composeRule.onNodeWithTag("fitnotes_mapping_0_overflow_map_existing").performClick()
    assertTrue(events.contains(FitNotesImportWizardUiEvent.MapToExistingClicked("Synthetic Press")))

    composeRule.onNodeWithTag("fitnotes_mapping_0_overflow_trigger").performClick()
    composeRule.onNodeWithTag("fitnotes_mapping_0_overflow_toggle_skip").performClick()
    assertTrue(events.contains(FitNotesImportWizardUiEvent.ToggleSkipExercise("Synthetic Press")))
  }

  @Test
  fun step2_counterweightDisambiguation_displaysAndTogglesSignInversion() {
    val events = mutableListOf<FitNotesImportWizardUiEvent>()
    val row = ExerciseMappingRowUi(
      importedName = "Assisted Pull-Up Machine",
      importedCategory = "Back",
      autoMatchedExerciseId = "ex_pullup",
      autoMatchedCanonicalName = "Pull-Up",
      confidence = MatchConfidence.SYNONYM,
      disambiguationKind = ImportDisambiguationKind.COUNTERWEIGHT_ASSISTED_BW,
      suggestedInvertWeightSign = true,
      invertWeightSign = true,
      occurrenceCount = 6,
      resolution = MappingResolution.Mapped("ex_pullup", "Pull-Up"),
    )

    val state = FitNotesImportWizardUiState(
      loadState = UiLoadState.Success(
        FitNotesImportWizardContent(
          step = WizardStep.STEP_2_MAPPING,
          mappingRows = listOf(row),
        ),
      ),
    )

    composeRule.setContent {
      FitNotesImportWizardScreen(state = state, onEvent = { events.add(it) })
    }

    composeRule.onNodeWithTag("fitnotes_mapping_row_assisted_pull_up_machine_disambiguation_card")
      .assertIsDisplayed()
    composeRule.onNodeWithTag("fitnotes_mapping_row_assisted_pull_up_machine_invert_sign_toggle")
      .performClick()
    assertTrue(events.contains(FitNotesImportWizardUiEvent.ToggleInvertWeightSign("Assisted Pull-Up Machine")))
  }

  @Test
  fun step3_allDuplicatesDisablesStartImport_andWarmupTogglesEmitEvents() {
    val events = mutableListOf<FitNotesImportWizardUiEvent>()
    val warmup = WarmupCandidateUi(
      rowKey = "w1",
      localDate = LocalDate.of(2026, 1, 8),
      importedExerciseName = "Synthetic Bench",
      rawWeight = 95.0,
      weightUnit = WeightUnit.LB,
      reps = 10,
      sessionTopWeight = 155.0,
      isWarmup = true,
    )
    val preview = ImportPreview(
      sourceFormat = FitNotesSourceFormat.FITNOTES_CSV,
      totalExercises = 1,
      totalSets = 4,
      totalBodyweightRows = 0,
      ignoredNonBodyweightRowsCount = 0,
      timedSessionsCount = 0,
      commentsCount = 0,
      duplicateSetsCount = 4,
      duplicateCommitsCount = 1,
      parsedBundle = SyntheticFixtures.fitNotesParsedBundle(FitNotesSourceFormat.FITNOTES_CSV),
    )

    var state by mutableStateOf(
      FitNotesImportWizardUiState(
        loadState = UiLoadState.Success(
          FitNotesImportWizardContent(
            step = WizardStep.STEP_3_REVIEW,
            preview = preview,
            dedupSummary = Step3DedupSummary(
              netNewCommitsCount = 0,
              duplicateCommitsCount = 1,
              netNewSetsCount = 0,
              duplicateSetsCount = 4,
              netNewBodyweightCount = 0,
            ),
            warmupRows = listOf(warmup),
          ),
        ),
      ),
    )

    composeRule.setContent {
      FitNotesImportWizardScreen(state = state, onEvent = { events.add(it) })
    }

    composeRule.onNodeWithTag("fitnotes_all_duplicates_banner").assertIsDisplayed()
    composeRule.onNodeWithTag("fitnotes_step3_start_import_button").assertIsNotEnabled()

    // Now test active warmups + enabled Start Import
    state = FitNotesImportWizardUiState(
      loadState = UiLoadState.Success(
        FitNotesImportWizardContent(
          step = WizardStep.STEP_3_REVIEW,
          preview = preview.copy(duplicateSetsCount = 1),
          dedupSummary = Step3DedupSummary(
            netNewCommitsCount = 1,
            duplicateCommitsCount = 0,
            netNewSetsCount = 3,
            duplicateSetsCount = 1,
            netNewBodyweightCount = 0,
          ),
          warmupRows = listOf(warmup),
        ),
      ),
    )

    composeRule.onNodeWithTag("fitnotes_step3_start_import_button").assertIsEnabled()
    composeRule.onNodeWithTag("fitnotes_step3_list")
      .performScrollToNode(hasTestTag("fitnotes_warmup_global_toggle"))
    composeRule.onNodeWithTag("fitnotes_warmup_global_toggle").performClick()
    assertTrue(events.contains(FitNotesImportWizardUiEvent.SetAllWarmups(false)))

    composeRule.onNodeWithTag("fitnotes_step3_list")
      .performScrollToNode(hasTestTag("fitnotes_warmup_set_toggle_w1"))
    composeRule.onNodeWithTag("fitnotes_warmup_set_toggle_w1").performClick()
    assertTrue(events.contains(FitNotesImportWizardUiEvent.ToggleWarmupRow("w1")))
  }

  @Test
  fun step4_progressCancelAndSummaryCardDone() {
    val events = mutableListOf<FitNotesImportWizardUiEvent>()
    var state by mutableStateOf(
      FitNotesImportWizardUiState(
        loadState = UiLoadState.Success(
          FitNotesImportWizardContent(
            step = WizardStep.STEP_4_EXECUTION,
            isImporting = true,
            importProgress = ImportProgress(
              stage = ImportStage.REPLAYING,
              completedItems = 3,
              totalItems = 10,
            ),
          ),
        ),
      ),
    )

    composeRule.setContent {
      FitNotesImportWizardScreen(state = state, onEvent = { events.add(it) })
    }

    composeRule.onNodeWithTag("fitnotes_step4_progress_card").assertIsDisplayed()
    composeRule.onNodeWithTag("fitnotes_step4_cancel_button").performClick()
    assertTrue(events.contains(FitNotesImportWizardUiEvent.CancelActiveImportClicked))

    state = FitNotesImportWizardUiState(
      loadState = UiLoadState.Success(
        FitNotesImportWizardContent(
          step = WizardStep.STEP_4_EXECUTION,
          isImporting = false,
          summaryCard = ImportSummaryCard(
            sourceFormat = FitNotesSourceFormat.FITNOTES_SQLITE,
            importedCommitsCount = 12,
            importedSetsCount = 48,
            importedCommentsCount = 9,
            importedBodyweightCount = 6,
            importedTimedSessionsCount = 10,
            skippedDuplicatesCount = 2,
            ignoredNonBodyweightRowsCount = 4,
            musclesExitingColdStart = listOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.BACK),
            resultingLifetimeAthleteLevel = 14,
            resultingCurrentSeasonalAthleteLevel = 5,
          ),
        ),
      ),
    )

    composeRule.onNodeWithTag("fitnotes_step4_summary_card").assertIsDisplayed()
    composeRule.onNodeWithTag("fitnotes_summary_cold_start").assertTextContains("Chest, Back", substring = true)
    composeRule.onNodeWithTag("fitnotes_step4_done_button").performClick()
    assertTrue(events.contains(FitNotesImportWizardUiEvent.DoneClicked))
  }
}
