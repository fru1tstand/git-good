package me.fru1t.gitgood.feature.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.BiologicalSex
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.feature.settings.contract.SettingsContent
import me.fru1t.gitgood.feature.settings.contract.SettingsUiEvent
import me.fru1t.gitgood.feature.settings.mapper.SettingsUiMapper

@Composable
internal fun UnitSystemSectionCard(
  unitSystem: UnitSystem,
  onSelectUnitSystem: (UnitSystem) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("settings_section_units"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "Units (Root-Level)")
      Text(
        text = "Switches displayed weights, distances, and localized achievement labels without mutating stored raw values.",
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        UnitSystem.entries.forEach { option ->
          val selected = unitSystem == option
          val label = SettingsUiMapper.unitSystemLabel(option)
          if (selected) {
            Button(
              onClick = { onSelectUnitSystem(option) },
              modifier = Modifier.weight(1f).testTag("settings_unit_${option.name}"),
            ) {
              Text(text = "$label (Active)")
            }
          } else {
            OutlinedButton(
              onClick = { onSelectUnitSystem(option) },
              modifier = Modifier.weight(1f).testTag("settings_unit_${option.name}"),
            ) {
              Text(text = label)
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun ScheduleSectionCard(
  content: SettingsContent,
  onEvent: (SettingsUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("settings_section_schedule"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "Schedule")
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(text = "Week-Start Day")
          Text(
            text = SettingsUiMapper.dayOfWeekLabel(content.weekStartDay),
            modifier = Modifier.testTag("settings_week_start_value"),
          )
        }
        OutlinedButton(
          onClick = { onEvent(SettingsUiEvent.OpenWeekStartPicker) },
          modifier = Modifier.testTag("settings_week_start_button"),
        ) {
          Text(text = "Change")
        }
      }
      Text(
        text = "Anchors Weekly Close, First Commit of the Week, and Non-Zero All-Muscles Bonus.",
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AthleteProfileAndDisplaySectionCard(
  content: SettingsContent,
  onEvent: (SettingsUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("settings_section_demographics"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = "Athlete Profile & Display")
        TextButton(
          onClick = { onEvent(SettingsUiEvent.ClearDemographicsClicked) },
          modifier = Modifier.testTag("settings_demographics_clear_button"),
        ) {
          Text(text = "Clear")
        }
      }

      Text(
        text = "Optional. Used strictly for Cold-Start population reference floors and informational balance cues.",
        modifier = Modifier.testTag("settings_demographics_note"),
      )

      OutlinedTextField(
        value = content.ageInput,
        onValueChange = { onEvent(SettingsUiEvent.AgeInputChanged(it)) },
        label = { Text(text = "Age (optional)") },
        singleLine = true,
        isError = content.ageError != null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().testTag("settings_age_input"),
      )
      val ageError = content.ageError
      if (ageError != null) {
        Text(
          text = ageError,
          modifier = Modifier.testTag("settings_age_error"),
        )
      }

      Text(text = "Biological Sex (optional)")
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        BiologicalSex.entries.forEach { sex ->
          SelectableChipButton(
            label = SettingsUiMapper.biologicalSexLabel(sex),
            selected = content.selectedSex == sex,
            onClick = { onEvent(SettingsUiEvent.BiologicalSexSelected(sex)) },
            tag = "settings_sex_${sex.name}",
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = "Stick Figure Mode (Anatomical Display)")
        Switch(
          checked = content.stickFigureMode,
          onCheckedChange = { onEvent(SettingsUiEvent.StickFigureModeChanged(it)) },
          modifier = Modifier.testTag("settings_stick_figure_toggle"),
        )
      }
    }
  }
}

@Composable
internal fun SelectableChipButton(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  tag: String,
  modifier: Modifier = Modifier,
) {
  if (selected) {
    Button(onClick = onClick, modifier = modifier.testTag(tag)) {
      Text(text = "$label *")
    }
  } else {
    OutlinedButton(onClick = onClick, modifier = modifier.testTag(tag)) {
      Text(text = label)
    }
  }
}
