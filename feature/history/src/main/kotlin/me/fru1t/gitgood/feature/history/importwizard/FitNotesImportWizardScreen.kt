package me.fru1t.gitgood.feature.history.importwizard

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState

/** Stateful Hilt-backed route for FitNotes Dual-Format Import Wizard (`View 24`). */
@Composable
fun FitNotesImportWizardRoute(
  onNavigate: (NavRoute) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
  selectedExerciseIdFlow: Flow<String?> = emptyFlow(),
  onConsumeSelectedExerciseId: () -> Unit = {},
  createdExerciseIdFlow: Flow<String?> = emptyFlow(),
  onConsumeCreatedExerciseId: () -> Unit = {},
  viewModel: FitNotesImportWizardViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  val sqlitePicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      viewModel.onEvent(
        FitNotesImportWizardUiEvent.OnFileUriSelected(FilePickerTarget.SQLITE_BACKUP, uri.toString()),
      )
    }
  }

  val workoutCsvPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      viewModel.onEvent(
        FitNotesImportWizardUiEvent.OnFileUriSelected(FilePickerTarget.WORKOUT_CSV, uri.toString()),
      )
    }
  }

  val bodyTrackerCsvPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      viewModel.onEvent(
        FitNotesImportWizardUiEvent.OnFileUriSelected(FilePickerTarget.BODY_TRACKER_CSV, uri.toString()),
      )
    }
  }

  LaunchedEffect(selectedExerciseIdFlow) {
    selectedExerciseIdFlow.collect { exerciseId ->
      if (!exerciseId.isNullOrBlank()) {
        viewModel.onEvent(FitNotesImportWizardUiEvent.OnExerciseSelected(exerciseId))
        onConsumeSelectedExerciseId()
      }
    }
  }

  LaunchedEffect(createdExerciseIdFlow) {
    createdExerciseIdFlow.collect { exerciseId ->
      if (!exerciseId.isNullOrBlank()) {
        viewModel.onEvent(FitNotesImportWizardUiEvent.OnExerciseCreated(exerciseId))
        onConsumeCreatedExerciseId()
      }
    }
  }

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is FitNotesImportWizardUiEffect.LaunchFilePicker -> when (effect.target) {
          FilePickerTarget.SQLITE_BACKUP -> sqlitePicker.launch(arrayOf("*/*"))
          FilePickerTarget.WORKOUT_CSV ->
            workoutCsvPicker.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
          FilePickerTarget.BODY_TRACKER_CSV ->
            bodyTrackerCsvPicker.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
        }
        is FitNotesImportWizardUiEffect.Navigate -> onNavigate(effect.route)
        FitNotesImportWizardUiEffect.NavigateBack -> onNavigateBack()
      }
    }
  }

  FitNotesImportWizardScreen(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

/** Stateless structural UI for FitNotes Dual-Format Import Wizard (`View 24`). */
@Composable
fun FitNotesImportWizardScreen(
  state: FitNotesImportWizardUiState,
  onEvent: (FitNotesImportWizardUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val successContent = (state.loadState as? UiLoadState.Success)?.data

  Scaffold(
    modifier = modifier
      .fillMaxSize()
      .testTag("fitnotes_wizard_screen"),
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Import from FitNotes",
            modifier = Modifier.testTag("fitnotes_wizard_title"),
          )
          if (successContent != null) {
            Text(
              text = "Step ${successContent.step.stepNumber} of 4 · ${successContent.step.title}",
              modifier = Modifier.testTag("fitnotes_step_indicator"),
            )
          }
        }
        if (successContent == null || (successContent.step != WizardStep.STEP_4_EXECUTION)) {
          TextButton(
            onClick = { onEvent(FitNotesImportWizardUiEvent.CloseWizardClicked) },
            modifier = Modifier.testTag("fitnotes_wizard_close_button"),
          ) {
            Text(text = "Close")
          }
        }
      }
      HorizontalDivider()

      StateHost(
        state = state.loadState,
        modifier = Modifier.weight(1f),
        onRetry = { onEvent(FitNotesImportWizardUiEvent.ReInspectClicked) },
        onEmptyAction = { onEvent(FitNotesImportWizardUiEvent.PickFileClicked(FilePickerTarget.SQLITE_BACKUP)) },
      ) { content ->
        when (content.step) {
          WizardStep.STEP_1_SOURCE -> FitNotesStep1SourceContent(content = content, onEvent = onEvent)
          WizardStep.STEP_2_MAPPING -> FitNotesStep2MappingContent(content = content, onEvent = onEvent)
          WizardStep.STEP_3_REVIEW -> FitNotesStep3ReviewContent(content = content, onEvent = onEvent)
          WizardStep.STEP_4_EXECUTION -> FitNotesStep4ExecutionContent(content = content, onEvent = onEvent)
        }
      }
    }
  }
}
