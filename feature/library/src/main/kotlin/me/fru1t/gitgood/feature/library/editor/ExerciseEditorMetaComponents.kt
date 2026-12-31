package me.fru1t.gitgood.feature.library.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import me.fru1t.gitgood.core.model.BODYWEIGHT_FRACTION_TIERS
import me.fru1t.gitgood.core.model.FixtureTag
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.displayLabel

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExerciseEditorMetaSection(
  content: ExerciseEditorContent,
  onEvent: (ExerciseEditorUiEvent) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(text = "Default Load Mode")
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      LoadMode.entries.forEach { mode ->
        FilterChip(
          selected = content.defaultLoadMode == mode,
          onClick = { onEvent(ExerciseEditorUiEvent.LoadModeSelected(mode)) },
          label = { Text(text = mode.displayLabel()) },
          modifier = Modifier.testTag("editor_load_mode_chip_${mode.name}"),
        )
      }
    }

    Text(text = "Bodyweight Fraction")
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      BODYWEIGHT_FRACTION_TIERS.forEach { tier ->
        val pct = (tier * 100).toInt()
        val label = when (pct) {
          0 -> "0% External"
          30 -> "30% Trunk/Leg"
          65 -> "65% Levered"
          100 -> "100% Full BW"
          else -> "$pct%"
        }
        FilterChip(
          selected = abs(content.bodyweightFraction - tier) <= 1e-6,
          onClick = { onEvent(ExerciseEditorUiEvent.BodyweightFractionSelected(tier)) },
          label = { Text(text = label) },
          modifier = Modifier.testTag("editor_bw_fraction_chip_$pct"),
        )
      }
    }

    Text(text = "Apparatus Fixtures")
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      FixtureTag.entries.forEach { fixture ->
        FilterChip(
          selected = fixture in content.fixtures,
          onClick = { onEvent(ExerciseEditorUiEvent.FixtureToggled(fixture)) },
          label = { Text(text = fixture.displayLabel()) },
          modifier = Modifier.testTag("editor_fixture_chip_${fixture.name}"),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val restLabel = content.defaultRestSeconds?.let { UnitFormatters.formatDuration(it) }
        ?: "Default (${UnitFormatters.formatDuration(content.globalDefaultRestSeconds)})"
      Text(
        text = "Default Rest: $restLabel",
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).padding(end = 8.dp),
      )
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (content.defaultRestSeconds != null) {
          TextButton(
            onClick = { onEvent(ExerciseEditorUiEvent.ClearRestOverrideClicked) },
            modifier = Modifier.testTag("editor_rest_clear_button"),
          ) { Text(text = "Clear", maxLines = 1, softWrap = false) }
        }
        OutlinedButton(
          onClick = { onEvent(ExerciseEditorUiEvent.OpenRestPickerClicked) },
          modifier = Modifier.testTag("editor_rest_pick_button"),
        ) { Text(text = "Set Rest", maxLines = 1, softWrap = false) }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Default Station: ${content.defaultStationLabel ?: "None"}",
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).padding(end = 8.dp),
      )
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (content.defaultStationPresetId != null || content.defaultStationLabel != null) {
          TextButton(
            onClick = { onEvent(ExerciseEditorUiEvent.ClearDefaultStationClicked) },
            modifier = Modifier.testTag("editor_station_clear_button"),
          ) { Text(text = "Clear", maxLines = 1, softWrap = false) }
        }
        OutlinedButton(
          onClick = { onEvent(ExerciseEditorUiEvent.PickDefaultStationClicked) },
          modifier = Modifier.testTag("editor_station_pick_button"),
        ) { Text(text = "Pick Station", maxLines = 1, softWrap = false) }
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
