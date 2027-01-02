package me.fru1t.gitgood.feature.workout.station

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.StationEquipmentCategory
import me.fru1t.gitgood.core.model.defaultStationCategory
import me.fru1t.gitgood.core.ui.displayLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Station Preset Editor form (hardware parameters only + Live Effective Load `L_eff` preview). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StationEditorSection(
  content: StationPresetContent,
  onEvent: (StationPresetUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = Modifier.fillMaxWidth().testTag("station_config_form"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    OutlinedTextField(
      value = content.presetNameInput,
      onValueChange = { onEvent(StationPresetUiEvent.PresetNameChanged(it)) },
      label = { Text("Station Name") },
      singleLine = true,
      isError = content.presetNameError != null,
      modifier = Modifier.fillMaxWidth().testTag("station_preset_name_input"),
    )
    content.presetNameError?.let {
      Text(it, style = typography.labelSm, color = colors.destructive, modifier = Modifier.testTag("station_preset_name_error"))
    }

    Text("EQUIPMENT GROUP", style = typography.monoMicro, color = colors.inkSecondary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      StationEquipmentCategory.entries.forEach { category ->
        SelectableStationChip(
          label = category.displayName,
          selected = content.editorCategory == category,
          onClick = { onEvent(StationPresetUiEvent.CategorySelected(category)) },
          tag = "station_category_${category.name}",
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text("COMPATIBLE EQUIPMENT", style = typography.monoMicro, color = colors.inkSecondary)
      TextButton(
        onClick = { onEvent(StationPresetUiEvent.ToggleShowAllEquipmentTypes) },
        modifier = Modifier.testTag("station_toggle_all_equipment"),
      ) {
        Text(
          text = if (content.editorShowAllEquipmentTypes) "Group Only" else "All Types",
          style = typography.monoLabelSm,
          color = colors.xpHi,
        )
      }
    }
    val candidateTypes = if (content.editorShowAllEquipmentTypes) {
      EquipmentType.entries
    } else {
      EquipmentType.entries.filter {
        it.defaultStationCategory() == content.editorCategory || it in content.editorSupportedTypes
      }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      candidateTypes.forEach { equip ->
        SelectableStationChip(
          label = equip.displayLabel(),
          selected = equip in content.editorSupportedTypes,
          onClick = { onEvent(StationPresetUiEvent.ToggleSupportedEquipmentType(equip)) },
          tag = "station_equip_type_${equip.name}",
        )
      }
    }
    content.supportedTypesError?.let {
      Text(it, style = typography.labelSm, color = colors.destructive, modifier = Modifier.testTag("station_supported_types_error"))
    }

    Text("PRIMARY INPUT UNIT", style = typography.monoMicro, color = colors.inkSecondary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      InputUnit.entries.forEach { unit ->
        SelectableStationChip(
          label = unit.name,
          selected = content.inputUnit == unit,
          onClick = { onEvent(StationPresetUiEvent.InputUnitSelected(unit)) },
          tag = "station_input_unit_${unit.name}",
        )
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

    HorizontalDivider(color = colors.border)
    StationEffectiveLoadPreviewSection(content = content, onEvent = onEvent)
  }
}

@Composable
private fun SelectableStationChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  tag: String,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(GitGoodRadii.sm),
    color = if (selected) colors.xpSoftFill else colors.interactive,
    border = BorderStroke(1.dp, if (selected) colors.xp else colors.border),
    modifier = Modifier.testTag(tag),
  ) {
    Text(
      text = label,
      style = typography.monoLabelSm,
      color = if (selected) colors.xpHi else colors.inkSecondary,
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
    )
  }
}
