package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.ModalScrimScaffold

/**
 * View 7 — Set Attributes Popover exposing multi-select toggles for `[W] Warmup`, `[D] Drop Set`,
 * `[F] Failure` (always manually overridable), `Finisher`, `[RP] Rest-Pause`, and parent
 * `Cut Short` toggle with canonical effect summaries.
 */
@Composable
fun SetAttributesPopover(
  state: SetEntryOverlayState.AttributesPopover,
  onEvent: (SetEntryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  ModalScrimScaffold(
    title = "Set Attributes — ${state.exerciseName}",
    onDismiss = { onEvent(SetEntryUiEvent.Dismiss) },
    dismissLabel = "Done",
    modifier = modifier.testTag("entry_attributes_popover"),
  ) {
    state.options.forEach { option ->
      val tag = "entry_attr_${option.attribute.name.lowercase()}"
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .testTag(tag)
          .clickable { onEvent(SetEntryUiEvent.ToggleAttribute(state.setId, option.attribute)) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(text = "${option.code} ${option.title}")
          Text(text = option.effectSummary)
        }
        Switch(
          checked = option.checked,
          onCheckedChange = {
            onEvent(SetEntryUiEvent.ToggleAttribute(state.setId, option.attribute))
          },
          modifier = Modifier.testTag("${tag}_switch"),
        )
      }
    }

    HorizontalDivider()
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("entry_attr_cut_short")
        .clickable {
          onEvent(SetEntryUiEvent.ToggleCutShort(state.draftExerciseId, !state.isCutShort))
        },
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(text = "Cut Short (Exercise)")
        Text(text = "Marks exercise stopped early; suppresses remaining auto-failure & PR check")
      }
      Switch(
        checked = state.isCutShort,
        onCheckedChange = { checked ->
          onEvent(SetEntryUiEvent.ToggleCutShort(state.draftExerciseId, checked))
        },
        modifier = Modifier.testTag("entry_attr_cut_short_switch"),
      )
    }
  }
}

/**
 * View 7 — Per-Set Freeform Note Modal with Clear and Save actions.
 */
@Composable
fun SetNoteModal(
  state: SetEntryOverlayState.NoteEditor,
  onEvent: (SetEntryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  var noteText by remember(state.setId, state.initialNote) {
    mutableStateOf(state.initialNote)
  }

  ModalScrimScaffold(
    title = "Set Note — ${state.exerciseName}",
    onDismiss = { onEvent(SetEntryUiEvent.Dismiss) },
    modifier = modifier.testTag("entry_note_modal"),
    footer = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = { noteText = "" },
          modifier = Modifier.weight(1f).testTag("entry_note_clear"),
        ) { Text("Clear") }
        TextButton(
          onClick = { onEvent(SetEntryUiEvent.Dismiss) },
          modifier = Modifier.weight(1f).testTag("entry_note_cancel"),
        ) { Text("Cancel") }
        Button(
          onClick = {
            onEvent(SetEntryUiEvent.SaveNote(state.setId, noteText.trim().ifEmpty { null }))
          },
          modifier = Modifier.weight(1f).testTag("entry_note_save"),
        ) { Text("Save") }
      }
    },
  ) {
    OutlinedTextField(
      value = noteText,
      onValueChange = { noteText = it },
      label = { Text("Per-set note") },
      placeholder = { Text("Add form cues, pain notes, or station details...") },
      minLines = 3,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("entry_note_input"),
    )
  }
}
