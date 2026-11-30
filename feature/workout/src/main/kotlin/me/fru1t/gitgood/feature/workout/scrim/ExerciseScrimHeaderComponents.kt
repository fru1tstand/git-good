package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScrimHeaderControlsSection(
  content: ExerciseScrimContent,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  var notesHadFocus by remember { mutableStateOf(false) }

  Column(
    modifier = Modifier.fillMaxWidth().testTag("scrim_header_controls"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    content.customSectionTitle?.let {
      Text(text = "Slot: $it", modifier = Modifier.testTag("scrim_custom_section_title"))
    }
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      OutlinedButton(
        onClick = { onEvent(ExerciseScrimUiEvent.OpenRestPicker) },
        modifier = Modifier.testTag("scrim_rest_pill"),
      ) { Text("⏱ ${content.restLabel} (Draft)") }

      OutlinedButton(
        onClick = { onEvent(ExerciseScrimUiEvent.OpenStationSheet) },
        modifier = Modifier.testTag("scrim_station_badge"),
      ) { Text(content.stationLabel) }

      OutlinedButton(
        onClick = { onEvent(ExerciseScrimUiEvent.OpenEditExercise) },
        modifier = Modifier.testTag("scrim_edit_exercise_button"),
      ) { Text("Edit Exercise") }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text("Cut Short")
      Switch(
        checked = content.isCutShort,
        onCheckedChange = { onEvent(ExerciseScrimUiEvent.ToggleCutShort) },
        modifier = Modifier.testTag("scrim_cut_short_toggle"),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedTextField(
        value = content.setupNotesInput,
        onValueChange = { onEvent(ExerciseScrimUiEvent.SetupNotesChanged(it)) },
        label = { Text("Setup Notes") },
        modifier = Modifier
          .weight(1f)
          .onFocusChanged { focusState ->
            if (focusState.isFocused) {
              notesHadFocus = true
            } else if (notesHadFocus) {
              notesHadFocus = false
              onEvent(ExerciseScrimUiEvent.SaveSetupNotes)
            }
          }
          .testTag("scrim_setup_notes_input"),
      )
      TextButton(
        onClick = { onEvent(ExerciseScrimUiEvent.SaveSetupNotes) },
        enabled = !content.isSavingNotes,
        modifier = Modifier.testTag("scrim_save_notes_button"),
      ) { Text(content.setupNotesStatus ?: "Save") }
    }
  }
}
