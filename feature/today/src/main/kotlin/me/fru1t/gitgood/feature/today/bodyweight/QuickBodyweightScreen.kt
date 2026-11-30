package me.fru1t.gitgood.feature.today.bodyweight

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState

@Composable
fun QuickBodyweightRoute(
  onBodyweightSaved: (recordId: String) -> Unit,
  onDismiss: (BodyweightCallerContext) -> Unit,
  onShowToast: (String) -> Unit,
  modifier: Modifier = Modifier,
  viewModel: QuickBodyweightViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is QuickBodyweightUiEffect.ShowCheckinXpToast -> {
          onShowToast("+${effect.xpAwarded} XP Bodyweight Check-In")
        }

        is QuickBodyweightUiEffect.SaveCompleted -> {
          onBodyweightSaved(effect.recordId)
        }

        is QuickBodyweightUiEffect.Dismissed -> {
          onDismiss(effect.callerContext)
        }
      }
    }
  }

  QuickBodyweightModalContent(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun QuickBodyweightModalContent(
  state: QuickBodyweightUiState,
  onEvent: (QuickBodyweightUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val title = when (val load = state.loadState) {
    is UiLoadState.Success -> if (load.data.isEditMode) "Edit Bodyweight" else "Quick Bodyweight"
    else -> "Quick Bodyweight"
  }
  ModalScrimScaffold(
    title = title,
    dismissLabel = "Cancel",
    onDismiss = { onEvent(QuickBodyweightUiEvent.DismissClicked) },
    modifier = modifier.testTag("bodyweight_modal"),
  ) {
    StateHost(
      state = state.loadState,
      onRetry = { onEvent(QuickBodyweightUiEvent.RetryLoad) },
    ) { content ->
      QuickBodyweightForm(
        content = content,
        onEvent = onEvent,
      )
    }
  }
}

@Composable
private fun QuickBodyweightForm(
  content: QuickBodyweightContent,
  onEvent: (QuickBodyweightUiEvent) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("bodyweight_form"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      text = content.callerContextNote,
      modifier = Modifier.testTag("bodyweight_context_note"),
    )

    if (content.bwEffLabel != null && content.bwEffSourceLabel != null) {
      Text(
        text = "Current Bodyweight_eff: ${content.bwEffLabel} (${content.bwEffSourceLabel})",
        modifier = Modifier.testTag("bodyweight_eff_summary"),
      )
    }

    OutlinedTextField(
      value = content.weightInput,
      onValueChange = { onEvent(QuickBodyweightUiEvent.WeightInputChanged(it)) },
      label = { Text(text = "Weight (${content.selectedUnit.name.lowercase()})") },
      singleLine = true,
      isError = content.weightError != null,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("bodyweight_weight_input"),
    )
    val weightError = content.weightError
    if (weightError != null) {
      Text(
        text = weightError,
        modifier = Modifier.testTag("bodyweight_weight_error"),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      WeightUnit.entries.forEach { unit ->
        val selected = content.selectedUnit == unit
        if (selected) {
          Button(
            onClick = { onEvent(QuickBodyweightUiEvent.UnitChanged(unit)) },
            modifier = Modifier
              .weight(1f)
              .testTag("bodyweight_unit_${unit.name}"),
          ) {
            Text(text = "${unit.name} (Selected)")
          }
        } else {
          OutlinedButton(
            onClick = { onEvent(QuickBodyweightUiEvent.UnitChanged(unit)) },
            modifier = Modifier
              .weight(1f)
              .testTag("bodyweight_unit_${unit.name}"),
          ) {
            Text(text = unit.name)
          }
        }
      }
    }

    OutlinedTextField(
      value = content.dateInputText,
      onValueChange = { onEvent(QuickBodyweightUiEvent.DateInputChanged(it)) },
      label = { Text(text = "Date (YYYY-MM-DD)") },
      singleLine = true,
      isError = content.dateError != null,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("bodyweight_date_input"),
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = { onEvent(QuickBodyweightUiEvent.StepDateBack) },
        modifier = Modifier
          .weight(1f)
          .testTag("bodyweight_date_prev"),
      ) {
        Text(text = "-1 day")
      }
      OutlinedButton(
        onClick = { onEvent(QuickBodyweightUiEvent.StepDateForward) },
        modifier = Modifier
          .weight(1f)
          .testTag("bodyweight_date_next"),
      ) {
        Text(text = "+1 day")
      }
    }
    val dateError = content.dateError
    if (dateError != null) {
      Text(
        text = dateError,
        modifier = Modifier.testTag("bodyweight_date_error"),
      )
    }

    val saveError = content.saveError
    if (saveError != null) {
      Text(
        text = saveError,
        modifier = Modifier.testTag("bodyweight_save_error"),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      TextButton(
        onClick = { onEvent(QuickBodyweightUiEvent.DismissClicked) },
        enabled = !content.isSaving,
        modifier = Modifier
          .weight(1f)
          .testTag("bodyweight_cancel_button"),
      ) {
        Text(text = "Cancel")
      }
      Button(
        onClick = { onEvent(QuickBodyweightUiEvent.SaveClicked) },
        enabled = !content.isSaving,
        modifier = Modifier
          .weight(1f)
          .testTag("bodyweight_save_button"),
      ) {
        Text(text = if (content.isSaving) "Saving…" else "Save")
      }
    }
  }
}
