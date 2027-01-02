package me.fru1t.gitgood.feature.workout.station

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.displayLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun StationEffectiveLoadPreviewSection(
  content: StationPresetContent,
  onEvent: (StationPresetUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = Modifier.fillMaxWidth().testTag("station_preview_section"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text("LIVE EFFECTIVE LOAD (L_eff) PREVIEW", style = typography.monoMicro, color = colors.inkSecondary)
    OutlinedTextField(
      value = content.previewRawInput,
      onValueChange = { onEvent(StationPresetUiEvent.PreviewRawInputChanged(it)) },
      label = { Text("Preview Raw Input (${content.inputUnit.name})") },
      singleLine = true,
      isError = content.previewRawError != null,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      modifier = Modifier.fillMaxWidth().testTag("station_preview_raw_input"),
    )
    content.previewRawError?.let {
      Text(it, style = typography.labelSm, color = colors.destructive, modifier = Modifier.testTag("station_preview_raw_error"))
    }

    if (content.isBodyweightToggleAllowed) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
          checked = content.isBodyweightRelative,
          onCheckedChange = { onEvent(StationPresetUiEvent.BodyweightRelativePreviewToggled(it)) },
          modifier = Modifier.testTag("station_bw_relative_toggle"),
        )
        Text(
          "Include Bodyweight_eff (${content.bwEffLabel ?: "None"})",
          style = typography.labelSm,
          color = colors.inkPrimary,
        )
      }
    } else if (content.isBodyweightRelative) {
      Text(
        "Mode: ${content.exerciseLoadMode.displayLabel()} · Bodyweight_eff: ${content.bwEffLabel ?: "None"}",
        style = typography.monoLabelSm,
        color = colors.inkSecondary,
      )
    }

    ObsidianCard(
      containerColor = colors.card,
      borderColor = colors.xpSoftBorder,
      contentPadding = PaddingValues(10.dp),
      modifier = Modifier.fillMaxWidth().testTag("station_effective_load_card"),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "Total Effective Load: ${content.effectiveLoadDisplay}",
          style = typography.monoTitleMd,
          color = colors.xpHi,
          modifier = Modifier.testTag("station_effective_load_value"),
        )
        if (abs(content.perSideEffectiveLoadSi - content.effectiveLoadSi) > 0.05) {
          Text(
            text = "Per-Side Calibration Load: ${content.perSideEffectiveLoadDisplay}",
            style = typography.monoLabelSm,
            color = colors.inkSecondary,
            modifier = Modifier.testTag("station_per_side_load_value"),
          )
        }
        if (content.isClampedToZero) {
          Text(
            text = "Assistance exceeds Bodyweight_eff — L_eff clamped to 0",
            style = typography.labelSm,
            color = colors.injury,
            modifier = Modifier.testTag("station_clamp_notice"),
          )
        }
      }
    }
  }
}
