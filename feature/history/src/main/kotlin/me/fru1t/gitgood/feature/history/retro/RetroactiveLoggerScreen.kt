package me.fru1t.gitgood.feature.history.retro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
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

/** Stateful Hilt-backed route for Retroactive Workout Logger (`View 23`). */
@Composable
fun RetroactiveLoggerRoute(
  onNavigate: (NavRoute) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
  selectedExerciseIdFlow: Flow<String?> = emptyFlow(),
  onConsumeSelectedExerciseId: () -> Unit = {},
  viewModel: RetroactiveLoggerViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(selectedExerciseIdFlow) {
    selectedExerciseIdFlow.collect { exerciseId ->
      if (!exerciseId.isNullOrBlank()) {
        viewModel.onEvent(RetroactiveLoggerUiEvent.OnExerciseSelected(exerciseId))
        onConsumeSelectedExerciseId()
      }
    }
  }

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is RetroactiveLoggerUiEffect.Navigate -> onNavigate(effect.route)
        RetroactiveLoggerUiEffect.NavigateBack -> onNavigateBack()
      }
    }
  }

  RetroactiveLoggerScreen(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

/** Stateless structural UI for Retroactive Workout Logger (`View 23`). */
@Composable
fun RetroactiveLoggerScreen(
  state: RetroactiveLoggerUiState,
  onEvent: (RetroactiveLoggerUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Scaffold(
    modifier = modifier
      .fillMaxSize()
      .testTag("retroactive_logger_screen"),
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
        Text(
          text = "Log Past Workout",
          modifier = Modifier.testTag("retro_header_title"),
        )
        TextButton(
          onClick = { onEvent(RetroactiveLoggerUiEvent.CancelClicked) },
          modifier = Modifier.testTag("retro_cancel_button"),
        ) {
          Text(text = "Cancel")
        }
      }
      HorizontalDivider()

      StateHost(
        state = state.loadState,
        modifier = Modifier.weight(1f),
      ) { content ->
        RetroactiveLoggerBody(
          content = content,
          onEvent = onEvent,
        )

        if (content.showTemplatePicker) {
          RetroTemplatePickerDialog(
            templates = content.availableTemplates,
            onSelect = { tplId, branchId ->
              onEvent(RetroactiveLoggerUiEvent.TemplateSelected(tplId, branchId))
            },
            onDismiss = { onEvent(RetroactiveLoggerUiEvent.DismissTemplatePicker) },
          )
        }

        if (content.showDiscardDialog) {
          RetroDiscardConfirmationDialog(
            onConfirm = { onEvent(RetroactiveLoggerUiEvent.ConfirmDiscard) },
            onDismiss = { onEvent(RetroactiveLoggerUiEvent.DismissDiscardDialog) },
          )
        }
      }
    }
  }
}

@Composable
private fun RetroactiveLoggerBody(
  content: RetroactiveLoggerContent,
  onEvent: (RetroactiveLoggerUiEvent) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    RetroDateAndSeasonSection(content = content, onEvent = onEvent)

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = { onEvent(RetroactiveLoggerUiEvent.OpenTemplatePicker) },
        modifier = Modifier
          .weight(1f)
          .testTag("retro_load_template_button"),
      ) {
        Text(
          text = content.selectedTemplateName?.let { "Template: $it" } ?: "Load from Template",
        )
      }
      Button(
        onClick = { onEvent(RetroactiveLoggerUiEvent.AddExerciseClicked) },
        modifier = Modifier
          .weight(1f)
          .testTag("retro_add_exercise_button"),
      ) {
        Text(text = "+ Add Exercise")
      }
    }

    if (content.exercises.isEmpty()) {
      OutlinedCard(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("retro_empty_exercises_card"),
      ) {
        Text(
          text = "No exercises added yet. Tap '+ Add Exercise' or 'Load from Template' to stage sets.",
          modifier = Modifier.padding(12.dp),
        )
      }
    } else {
      content.exercises.forEachIndexed { idx, exercise ->
        RetroExerciseCard(
          exercise = exercise,
          exerciseIndex = idx,
          totalExercises = content.exercises.size,
          unitSystem = content.unitSystem,
          onEvent = onEvent,
        )
      }
    }

    RetroMetadataSection(content = content, onEvent = onEvent)

    val saveError = content.saveError
    if (saveError != null) {
      OutlinedCard(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("retro_save_error_banner"),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = saveError, modifier = Modifier.weight(1f))
          TextButton(onClick = { onEvent(RetroactiveLoggerUiEvent.DismissError) }) {
            Text(text = "Dismiss")
          }
        }
      }
    }

    Button(
      onClick = { onEvent(RetroactiveLoggerUiEvent.SaveClicked) },
      enabled = content.canSave,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("retro_save_button"),
    ) {
      Text(text = if (content.isSaving) "Saving & Finalizing..." else "Save Past Commit")
    }
  }
}
