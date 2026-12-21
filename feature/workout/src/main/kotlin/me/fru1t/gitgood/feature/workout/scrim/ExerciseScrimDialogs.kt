package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun ScrimSetEditDialog(
  dialog: ScrimSetEditDialogState,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  AlertDialog(
    onDismissRequest = { onEvent(ExerciseScrimUiEvent.DismissEditSetMetrics) },
    containerColor = colors.elevated,
    titleContentColor = colors.inkPrimary,
    textContentColor = colors.inkSecondary,
    modifier = Modifier.testTag("scrim_edit_set_dialog"),
    title = { Text("Edit Set Metrics") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = dialog.anchorInput,
          onValueChange = { onEvent(ExerciseScrimUiEvent.EditSetDialogAnchorChanged(it)) },
          label = { Text("Anchor / Load") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth().testTag("scrim_edit_set_anchor"),
        )
        OutlinedTextField(
          value = dialog.reactiveInput,
          onValueChange = { onEvent(ExerciseScrimUiEvent.EditSetDialogReactiveChanged(it)) },
          label = { Text("Reps / Reactive") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("scrim_edit_set_reactive"),
        )
        dialog.error?.let {
          Text(text = it, modifier = Modifier.testTag("scrim_edit_set_error"))
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onEvent(ExerciseScrimUiEvent.ConfirmEditSetMetrics) },
        modifier = Modifier.testTag("scrim_edit_set_confirm"),
      ) { Text("Save") }
    },
    dismissButton = {
      TextButton(
        onClick = { onEvent(ExerciseScrimUiEvent.DismissEditSetMetrics) },
        modifier = Modifier.testTag("scrim_edit_set_cancel"),
      ) { Text("Cancel") }
    },
  )
}

@Composable
internal fun ScrimSetNoteDialog(
  dialog: ScrimSetNoteDialogState,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  AlertDialog(
    onDismissRequest = { onEvent(ExerciseScrimUiEvent.DismissSetNoteDialog) },
    containerColor = colors.elevated,
    titleContentColor = colors.inkPrimary,
    textContentColor = colors.inkSecondary,
    modifier = Modifier.testTag("scrim_set_note_dialog"),
    title = { Text("Set Note") },
    text = {
      OutlinedTextField(
        value = dialog.noteInput,
        onValueChange = { onEvent(ExerciseScrimUiEvent.SetNoteDialogChanged(it)) },
        label = { Text("Note") },
        modifier = Modifier.fillMaxWidth().testTag("scrim_set_note_input"),
      )
    },
    confirmButton = {
      Button(
        onClick = { onEvent(ExerciseScrimUiEvent.ConfirmSetNote) },
        modifier = Modifier.testTag("scrim_set_note_confirm"),
      ) { Text("Save") }
    },
    dismissButton = {
      TextButton(
        onClick = { onEvent(ExerciseScrimUiEvent.DismissSetNoteDialog) },
        modifier = Modifier.testTag("scrim_set_note_cancel"),
      ) { Text("Cancel") }
    },
  )
}

@Composable
internal fun ScrimSetSplitDialog(
  dialog: ScrimSetSplitDialogState,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  AlertDialog(
    onDismissRequest = { onEvent(ExerciseScrimUiEvent.DismissSetSplitDialog) },
    containerColor = colors.elevated,
    titleContentColor = colors.inkPrimary,
    textContentColor = colors.inkSecondary,
    modifier = Modifier.testTag("scrim_set_split_dialog"),
    title = { Text("Unilateral L / R Split") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(
            checked = dialog.enabled,
            onCheckedChange = { onEvent(ExerciseScrimUiEvent.SetSplitDialogEnabledChanged(it)) },
            modifier = Modifier.testTag("scrim_set_split_enabled"),
          )
          Text("Enable L / R split")
        }
        if (dialog.enabled) {
          OutlinedTextField(
            value = dialog.leftInput,
            onValueChange = { onEvent(ExerciseScrimUiEvent.SetSplitDialogLeftChanged(it)) },
            label = { Text("Left") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("scrim_set_split_left"),
          )
          OutlinedTextField(
            value = dialog.rightInput,
            onValueChange = { onEvent(ExerciseScrimUiEvent.SetSplitDialogRightChanged(it)) },
            label = { Text("Right") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("scrim_set_split_right"),
          )
        }
        dialog.error?.let {
          Text(text = it, modifier = Modifier.testTag("scrim_set_split_error"))
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onEvent(ExerciseScrimUiEvent.ConfirmSetSplit) },
        modifier = Modifier.testTag("scrim_set_split_confirm"),
      ) { Text("Save") }
    },
    dismissButton = {
      TextButton(
        onClick = { onEvent(ExerciseScrimUiEvent.DismissSetSplitDialog) },
        modifier = Modifier.testTag("scrim_set_split_cancel"),
      ) { Text("Cancel") }
    },
  )
}
