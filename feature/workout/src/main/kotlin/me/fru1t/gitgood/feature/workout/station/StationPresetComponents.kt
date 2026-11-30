package me.fru1t.gitgood.feature.workout.station

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu

@Composable
internal fun StationSavedPresetsSection(
  content: StationPresetContent,
  onEvent: (StationPresetUiEvent) -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth().testTag("station_presets_section"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text("Saved Station Presets")
    if (content.presets.isEmpty()) {
      OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("station_presets_empty")) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("No custom presets yet", modifier = Modifier.weight(1f))
          OutlinedButton(
            onClick = { onEvent(StationPresetUiEvent.ApplyStandardDefaultClicked) },
            modifier = Modifier.testTag("station_standard_default_button"),
          ) { Text("Standard (1:1, Total)") }
        }
      }
    } else {
      content.presets.forEach { preset ->
        OutlinedCard(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onEvent(StationPresetUiEvent.SelectPresetClicked(preset.id)) }
            .testTag("station_preset_row_${preset.id}"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              val marker = if (preset.isSelected) " (Active)" else ""
              Text("${preset.name}$marker")
              Text(preset.summaryLabel)
            }
            RowOverflowFallbackMenu(
              actions = listOf(
                OverflowMenuAction("apply", "Apply"),
                OverflowMenuAction("edit", "Edit"),
                OverflowMenuAction("delete", "Delete", isDestructive = true),
              ),
              onActionClick = { action ->
                when (action.id) {
                  "apply" -> onEvent(StationPresetUiEvent.SelectPresetClicked(preset.id))
                  "edit" -> onEvent(StationPresetUiEvent.EditPresetClicked(preset.id))
                  "delete" -> onEvent(StationPresetUiEvent.DeletePresetClicked(preset.id))
                }
              },
              tagPrefix = "station_preset_${preset.id}",
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StationConfigFormSection(
  content: StationPresetContent,
  onEvent: (StationPresetUiEvent) -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth().testTag("station_config_form"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text("Load Mode")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      LoadMode.entries.forEach { mode ->
        val selected = content.loadMode == mode
        val label = when (mode) {
          LoadMode.TOTAL -> "Total (1x)"
          LoadMode.PER_HAND -> "Per-Hand (2x)"
          LoadMode.UNILATERAL -> "Unilateral (1x)"
        }
        if (selected) {
          Button(
            onClick = { onEvent(StationPresetUiEvent.LoadModeSelected(mode)) },
            modifier = Modifier.testTag("station_load_mode_${mode.name}"),
          ) { Text("$label ✓") }
        } else {
          OutlinedButton(
            onClick = { onEvent(StationPresetUiEvent.LoadModeSelected(mode)) },
            modifier = Modifier.testTag("station_load_mode_${mode.name}"),
          ) { Text(label) }
        }
      }
    }

    Text("Input Unit")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      InputUnit.entries.forEach { unit ->
        val selected = content.inputUnit == unit
        if (selected) {
          Button(
            onClick = { onEvent(StationPresetUiEvent.InputUnitSelected(unit)) },
            modifier = Modifier.testTag("station_input_unit_${unit.name}"),
          ) { Text("${unit.name} ✓") }
        } else {
          OutlinedButton(
            onClick = { onEvent(StationPresetUiEvent.InputUnitSelected(unit)) },
            modifier = Modifier.testTag("station_input_unit_${unit.name}"),
          ) { Text(unit.name) }
        }
      }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedTextField(
        value = content.pulleyRatioInput,
        onValueChange = { onEvent(StationPresetUiEvent.PulleyRatioChanged(it)) },
        label = { Text("Pulley Ratio") },
        singleLine = true,
        isError = content.pulleyRatioError != null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.weight(1f).testTag("station_pulley_ratio_input"),
      )
      OutlinedTextField(
        value = content.baseWeightInput,
        onValueChange = { onEvent(StationPresetUiEvent.BaseWeightChanged(it)) },
        label = { Text("Base (${content.inputUnit.name})") },
        singleLine = true,
        isError = content.baseWeightError != null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.weight(1f).testTag("station_base_weight_input"),
      )
      OutlinedTextField(
        value = content.incrementStepInput,
        onValueChange = { onEvent(StationPresetUiEvent.IncrementStepChanged(it)) },
        label = { Text("Step (${content.inputUnit.name})") },
        singleLine = true,
        isError = content.incrementStepError != null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.weight(1f).testTag("station_increment_step_input"),
      )
    }

    content.pulleyRatioError?.let { Text(it, modifier = Modifier.testTag("station_pulley_ratio_error")) }
    content.baseWeightError?.let { Text(it, modifier = Modifier.testTag("station_base_weight_error")) }
    content.incrementStepError?.let { Text(it, modifier = Modifier.testTag("station_increment_step_error")) }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedTextField(
        value = content.presetNameInput,
        onValueChange = { onEvent(StationPresetUiEvent.PresetNameChanged(it)) },
        label = { Text(if (content.editingPresetId != null) "Edit Preset Name" else "Preset Name") },
        singleLine = true,
        isError = content.presetNameError != null,
        modifier = Modifier.weight(1f).testTag("station_preset_name_input"),
      )
      OutlinedButton(
        onClick = { onEvent(StationPresetUiEvent.SavePresetClicked) },
        enabled = !content.isSaving,
        modifier = Modifier.testTag("station_save_preset_button"),
      ) { Text(if (content.editingPresetId != null) "Update Preset" else "Save Preset") }
    }
    content.presetNameError?.let { Text(it, modifier = Modifier.testTag("station_preset_name_error")) }
  }
}

@Composable
internal fun StationEffectiveLoadAndPlatesSection(
  content: StationPresetContent,
  onEvent: (StationPresetUiEvent) -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth().testTag("station_preview_section"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text("Live Effective Load (L_eff) Preview")
    OutlinedTextField(
      value = content.previewRawInput,
      onValueChange = { onEvent(StationPresetUiEvent.PreviewRawInputChanged(it)) },
      label = { Text("Preview Raw Input (${content.inputUnit.name})") },
      singleLine = true,
      isError = content.previewRawError != null,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      modifier = Modifier.fillMaxWidth().testTag("station_preview_raw_input"),
    )
    content.previewRawError?.let { Text(it, modifier = Modifier.testTag("station_preview_raw_error")) }

    if (content.isBodyweightToggleAllowed) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
          checked = content.isBodyweightRelative,
          onCheckedChange = { onEvent(StationPresetUiEvent.BodyweightRelativePreviewToggled(it)) },
          modifier = Modifier.testTag("station_bw_relative_toggle"),
        )
        Text("Include Bodyweight_eff (${content.bwEffLabel ?: "None"})")
      }
    } else if (content.isBodyweightRelative) {
      Text("Bodyweight_eff: ${content.bwEffLabel ?: "None"}")
    }

    OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("station_effective_load_card")) {
      Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "Effective Load (L_eff): ${content.effectiveLoadDisplay}",
          modifier = Modifier.testTag("station_effective_load_value"),
        )
        if (content.isClampedToZero) {
          Text(
            text = "Assistance exceeds Bodyweight_eff — L_eff clamped to 0",
            modifier = Modifier.testTag("station_clamp_notice"),
          )
        }
      }
    }

    OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("station_plate_calc_card")) {
      Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Plate Calculator (Per Side)")
          TextButton(
            onClick = { onEvent(StationPresetUiEvent.TogglePlateCalculator) },
            modifier = Modifier.testTag("station_plate_calc_toggle"),
          ) { Text(if (content.plateBreakdownExpanded) "Hide" else "Show") }
        }
        if (content.plateBreakdownExpanded) {
          val plates = content.plateBreakdown
          if (!plates.isSupported || plates.message != null) {
            Text(plates.message.orEmpty(), modifier = Modifier.testTag("station_plate_calc_message"))
          } else {
            Text(plates.perSideTotalLabel, modifier = Modifier.testTag("station_plate_calc_total"))
            if (plates.perSidePlates.isEmpty()) {
              Text("No plates needed.")
            } else {
              Text(plates.perSidePlates.joinToString(", ") { (w, count) -> "${count}× $w" })
            }
            plates.remainderLabel?.let { Text("Remainder: $it / side") }
          }
        }
      }
    }
  }
}
