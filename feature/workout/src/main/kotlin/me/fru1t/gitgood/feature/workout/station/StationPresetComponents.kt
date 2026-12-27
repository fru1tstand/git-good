package me.fru1t.gitgood.feature.workout.station

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun StationSavedPresetsSection(
  content: StationPresetContent,
  onEvent: (StationPresetUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Column(
    modifier = Modifier.fillMaxWidth().testTag("station_presets_section"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text("SAVED STATION PRESETS", style = typography.monoMicro, color = colors.inkSecondary)
    if (content.presets.isEmpty()) {
      ObsidianCard(
        containerColor = colors.card,
        borderColor = colors.border,
        contentPadding = PaddingValues(10.dp),
        modifier = Modifier.fillMaxWidth().testTag("station_presets_empty"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("No custom presets yet", style = typography.labelSm, color = colors.inkSecondary, modifier = Modifier.weight(1f))
          OutlinedButton(
            onClick = { onEvent(StationPresetUiEvent.ApplyStandardDefaultClicked) },
            shape = RoundedCornerShape(GitGoodRadii.sm),
            border = BorderStroke(1.dp, colors.borderStrong),
            colors = ButtonDefaults.outlinedButtonColors(
              containerColor = colors.interactive,
              contentColor = colors.inkPrimary,
            ),
            modifier = Modifier.testTag("station_standard_default_button"),
          ) { Text("Standard (1:1, Single)", style = typography.monoLabelSm) }
        }
      }
    } else {
      content.presets.forEach { preset ->
        ObsidianCard(
          onClick = { onEvent(StationPresetUiEvent.SelectPresetClicked(preset.id)) },
          containerColor = if (preset.isSelected) colors.xpSoftFill else colors.card,
          borderColor = if (preset.isSelected) colors.xp else colors.border,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.fillMaxWidth().testTag("station_preset_row_${preset.id}"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              val marker = if (preset.isSelected) " (Active)" else ""
              Text("${preset.name}$marker", style = typography.titleMd, color = colors.inkPrimary)
              Text(preset.summaryLabel, style = typography.monoLabelSm, color = colors.inkSecondary)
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
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = Modifier.fillMaxWidth().testTag("station_config_form"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text("IMPLEMENTS (HARDWARE RIGGING)", style = typography.monoMicro, color = colors.inkSecondary)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      listOf(1 to "1× Single / Bar", 2 to "2× Pair / Dual").forEach { (count, label) ->
        val selected = content.implementCount == count
        if (selected) {
          Button(
            onClick = { onEvent(StationPresetUiEvent.ImplementCountSelected(count)) },
            shape = RoundedCornerShape(GitGoodRadii.sm),
            colors = ButtonDefaults.buttonColors(containerColor = colors.xp, contentColor = colors.inkInverse),
            modifier = Modifier.weight(1f).testTag("station_implement_count_$count"),
          ) { Text("$label ✓", style = typography.monoLabelSm) }
        } else {
          OutlinedButton(
            onClick = { onEvent(StationPresetUiEvent.ImplementCountSelected(count)) },
            shape = RoundedCornerShape(GitGoodRadii.sm),
            border = BorderStroke(1.dp, colors.borderStrong),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = colors.interactive, contentColor = colors.inkPrimary),
            modifier = Modifier.weight(1f).testTag("station_implement_count_$count"),
          ) { Text(label, style = typography.monoLabelSm) }
        }
      }
    }

    Text("INPUT UNIT", style = typography.monoMicro, color = colors.inkSecondary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      InputUnit.entries.forEach { unit ->
        val selected = content.inputUnit == unit
        if (selected) {
          Button(
            onClick = { onEvent(StationPresetUiEvent.InputUnitSelected(unit)) },
            shape = RoundedCornerShape(GitGoodRadii.sm),
            colors = ButtonDefaults.buttonColors(containerColor = colors.xp, contentColor = colors.inkInverse),
            modifier = Modifier.testTag("station_input_unit_${unit.name}"),
          ) { Text("${unit.name} ✓", style = typography.monoLabelSm) }
        } else {
          OutlinedButton(
            onClick = { onEvent(StationPresetUiEvent.InputUnitSelected(unit)) },
            shape = RoundedCornerShape(GitGoodRadii.sm),
            border = BorderStroke(1.dp, colors.borderStrong),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = colors.interactive, contentColor = colors.inkPrimary),
            modifier = Modifier.testTag("station_input_unit_${unit.name}"),
          ) { Text(unit.name, style = typography.monoLabelSm) }
        }
      }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedTextField(
        value = content.pulleyRatioInput,
        onValueChange = { onEvent(StationPresetUiEvent.PulleyRatioChanged(it)) },
        label = { Text("Pulley") },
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
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedTextField(
        value = content.incrementStepInput,
        onValueChange = { onEvent(StationPresetUiEvent.IncrementStepChanged(it)) },
        label = { Text("Fine Step (${content.inputUnit.name})") },
        singleLine = true,
        isError = content.incrementStepError != null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.weight(1f).testTag("station_increment_step_input"),
      )
      OutlinedTextField(
        value = content.largeIncrementStepInput,
        onValueChange = { onEvent(StationPresetUiEvent.LargeIncrementStepChanged(it)) },
        label = { Text("Large Step (opt)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.weight(1f).testTag("station_large_step_input"),
      )
    }

    content.pulleyRatioError?.let {
      Text(it, style = typography.labelSm, color = colors.destructive, modifier = Modifier.testTag("station_pulley_ratio_error"))
    }
    content.baseWeightError?.let {
      Text(it, style = typography.labelSm, color = colors.destructive, modifier = Modifier.testTag("station_base_weight_error"))
    }
    content.incrementStepError?.let {
      Text(it, style = typography.labelSm, color = colors.destructive, modifier = Modifier.testTag("station_increment_step_error"))
    }

    Text("PER-UNIT STEP DEFAULTS", style = typography.monoMicro, color = colors.inkSecondary)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf(InputUnit.LB, InputUnit.KG, InputUnit.PSI).forEach { unit ->
        val unitSteps = content.stepsByUnit[unit] ?: UnitStepInputs()
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(unit.name, style = typography.monoLabelSm, color = colors.inkSecondary, modifier = Modifier.weight(0.4f))
          OutlinedTextField(
            value = unitSteps.fineInput,
            onValueChange = { onEvent(StationPresetUiEvent.UnitStepsChanged(unit, it, unitSteps.largeInput)) },
            label = { Text("Fine") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f).testTag("station_steps_${unit.name}_fine"),
          )
          OutlinedTextField(
            value = unitSteps.largeInput,
            onValueChange = { onEvent(StationPresetUiEvent.UnitStepsChanged(unit, unitSteps.fineInput, it)) },
            label = { Text("Large") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f).testTag("station_steps_${unit.name}_large"),
          )
        }
      }
    }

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
        shape = RoundedCornerShape(GitGoodRadii.sm),
        border = BorderStroke(1.dp, colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = colors.interactive, contentColor = colors.inkPrimary),
        modifier = Modifier.testTag("station_save_preset_button"),
      ) { Text(if (content.editingPresetId != null) "Update" else "Save", style = typography.labelSm) }
    }
    content.presetNameError?.let {
      Text(it, style = typography.labelSm, color = colors.destructive, modifier = Modifier.testTag("station_preset_name_error"))
    }
  }
}
