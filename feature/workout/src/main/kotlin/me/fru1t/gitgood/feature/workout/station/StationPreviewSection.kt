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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun StationEffectiveLoadAndPlatesSection(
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
        "Bodyweight_eff: ${content.bwEffLabel ?: "None"}",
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
          text = "Effective Load (L_eff): ${content.effectiveLoadDisplay}",
          style = typography.monoTitleMd,
          color = colors.xpHi,
          modifier = Modifier.testTag("station_effective_load_value"),
        )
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

    ObsidianCard(
      containerColor = colors.card,
      borderColor = colors.border,
      contentPadding = PaddingValues(10.dp),
      modifier = Modifier.fillMaxWidth().testTag("station_plate_calc_card"),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Plate Calculator (Per Side)", style = typography.titleMd, color = colors.inkPrimary)
          TextButton(
            onClick = { onEvent(StationPresetUiEvent.TogglePlateCalculator) },
            modifier = Modifier.testTag("station_plate_calc_toggle"),
          ) {
            Text(
              if (content.plateBreakdownExpanded) "Hide" else "Show",
              style = typography.monoLabelSm,
              color = colors.xpHi,
            )
          }
        }
        if (content.plateBreakdownExpanded) {
          val plates = content.plateBreakdown
          if (!plates.isSupported || plates.message != null) {
            Text(
              plates.message.orEmpty(),
              style = typography.labelSm,
              color = colors.inkSecondary,
              modifier = Modifier.testTag("station_plate_calc_message"),
            )
          } else {
            Text(
              plates.perSideTotalLabel,
              style = typography.monoBodyMd,
              color = colors.commitHi,
              modifier = Modifier.testTag("station_plate_calc_total"),
            )
            if (plates.perSidePlates.isEmpty()) {
              Text("No plates needed.", style = typography.labelSm, color = colors.inkSecondary)
            } else {
              Text(
                plates.perSidePlates.joinToString(", ") { (w, count) -> "${count}× $w" },
                style = typography.monoLabelSm,
                color = colors.inkPrimary,
              )
            }
            plates.remainderLabel?.let {
              Text("Remainder: $it / side", style = typography.monoMicro, color = colors.inkMuted)
            }
          }
        }
      }
    }
  }
}
