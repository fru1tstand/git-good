package me.fru1t.gitgood.feature.library.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.UnitFormatters

@Composable
internal fun ExerciseEditorMetaSection(
  content: ExerciseEditorContent,
  onEvent: (ExerciseEditorUiEvent) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val restLabel = content.defaultRestSeconds?.let { UnitFormatters.formatDuration(it) }
        ?: "Global (${UnitFormatters.formatDuration(content.globalDefaultRestSeconds)})"
      Text(text = "Default Rest: $restLabel")
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (content.defaultRestSeconds != null) {
          TextButton(
            onClick = { onEvent(ExerciseEditorUiEvent.ClearRestOverrideClicked) },
            modifier = Modifier.testTag("editor_rest_clear_button"),
          ) { Text(text = "Clear") }
        }
        OutlinedButton(
          onClick = { onEvent(ExerciseEditorUiEvent.OpenRestPickerClicked) },
          modifier = Modifier.testTag("editor_rest_pick_button"),
        ) { Text(text = "Set Rest") }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "Default Station: ${content.defaultStationLabel ?: "None"}")
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (content.defaultStationPresetId != null || content.defaultStationLabel != null) {
          TextButton(
            onClick = { onEvent(ExerciseEditorUiEvent.ClearDefaultStationClicked) },
            modifier = Modifier.testTag("editor_station_clear_button"),
          ) { Text(text = "Clear") }
        }
        OutlinedButton(
          onClick = { onEvent(ExerciseEditorUiEvent.PickDefaultStationClicked) },
          modifier = Modifier.testTag("editor_station_pick_button"),
        ) { Text(text = "Pick Station") }
      }
    }

    OutlinedTextField(
      value = content.setupNotes,
      onValueChange = { onEvent(ExerciseEditorUiEvent.SetupNotesChanged(it)) },
      label = { Text(text = "Setup Notes (pins, seat height, grip)") },
      modifier = Modifier.fillMaxWidth().testTag("editor_setup_notes_input"),
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "Bodyweight-Relative Exercise")
      Switch(
        checked = content.isBodyweightRelative,
        onCheckedChange = { onEvent(ExerciseEditorUiEvent.BodyweightRelativeToggled(it)) },
        modifier = Modifier.testTag("editor_bodyweight_switch"),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "Hidden from Quick Search")
      Switch(
        checked = content.isHidden,
        onCheckedChange = { onEvent(ExerciseEditorUiEvent.HiddenToggled(it)) },
        modifier = Modifier.testTag("editor_hidden_switch"),
      )
    }

    if (content.versionHistory.isNotEmpty()) {
      VersionHistorySection(content = content, onEvent = onEvent)
    }
  }
}

@Composable
internal fun VersionHistorySection(
  content: ExerciseEditorContent,
  onEvent: (ExerciseEditorUiEvent) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    OutlinedButton(
      onClick = { onEvent(ExerciseEditorUiEvent.ToggleVersionHistory) },
      modifier = Modifier.fillMaxWidth().testTag("editor_version_history_toggle"),
    ) {
      Text(
        text = if (content.isVersionHistoryExpanded) {
          "Hide Version History (${content.versionHistory.size})"
        } else {
          "Show Version History (${content.versionHistory.size})"
        },
      )
    }
    if (content.isVersionHistoryExpanded) {
      Column(
        modifier = Modifier.testTag("editor_version_history_list"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        content.versionHistory.forEach { ver ->
          OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("editor_version_row_${ver.versionNum}")) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(text = "v${ver.versionNum} · ${ver.commitsCount} commits · Family: ${ver.familyName}")
              Text(text = "${ver.profileSummary} · Cost: ${ver.systemicCostFactor}")
              Text(text = ver.musclesSummary)
            }
          }
        }
      }
    }
  }
}
