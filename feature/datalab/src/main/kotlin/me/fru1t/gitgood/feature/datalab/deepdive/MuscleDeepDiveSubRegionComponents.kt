package me.fru1t.gitgood.feature.datalab.deepdive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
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
import me.fru1t.gitgood.core.model.SubRegionWindow

@Composable
internal fun SubRegionBalanceCard(
  subRegion: SubRegionSectionUi,
  isSubmitting: Boolean,
  onEvent: (MuscleDeepDiveUiEvent) -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("datalab_deepdive_subregion_card"),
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
        Text(text = "Sub-Region Balance")
        OutlinedButton(
          onClick = { onEvent(MuscleDeepDiveUiEvent.OpenSubRegionEditor) },
          modifier = Modifier.testTag("datalab_deepdive_subregion_edit_button"),
        ) {
          Text(text = "Edit Target %")
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        SubRegionWindow.entries.forEach { window ->
          val label = MuscleDeepDiveUiMapper.formatWindowLabel(window)
          val tag = "datalab_deepdive_subregion_window_${window.name}"
          if (subRegion.window == window) {
            Button(
              onClick = { onEvent(MuscleDeepDiveUiEvent.SelectSubRegionWindow(window)) },
              modifier = Modifier.weight(1f).testTag(tag),
            ) { Text(text = label) }
          } else {
            OutlinedButton(
              onClick = { onEvent(MuscleDeepDiveUiEvent.SelectSubRegionWindow(window)) },
              modifier = Modifier.weight(1f).testTag(tag),
            ) { Text(text = label) }
          }
        }
      }

      Text(text = subRegion.l1ErrorLabel)

      if (subRegion.rows.isEmpty()) {
        Text(text = "No sub-region volume recorded in this window.")
      } else {
        subRegion.rows.forEach { row ->
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("datalab_deepdive_subregion_row_${row.subRegion.name}"),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(text = row.label)
              if (row.isBonusOnly) {
                Text(
                  text = "Bonus (0%) · Actual ${row.actualPct.toInt()}%",
                  modifier = Modifier.testTag("datalab_deepdive_subregion_bonus_${row.subRegion.name}"),
                )
              } else {
                Text(
                  text = "Actual ${row.actualPct.toInt()}% / Target ${row.targetPct.toInt()}% (${row.deltaLabel})",
                )
              }
            }
            LinearProgressIndicator(
              progress = { (row.actualPct / 100.0).toFloat().coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      }

      subRegion.editor?.let { editor ->
        SubRegionTargetEditorCard(
          editor = editor,
          isSubmitting = isSubmitting,
          onEvent = onEvent,
        )
      }
    }
  }
}

@Composable
private fun SubRegionTargetEditorCard(
  editor: SubRegionEditorUi,
  isSubmitting: Boolean,
  onEvent: (MuscleDeepDiveUiEvent) -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("datalab_deepdive_subregion_editor"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "Edit Sub-Region Target Shares (Must Sum to 100%)")

      editor.inputs.forEach { input ->
        OutlinedTextField(
          value = input.pctText,
          onValueChange = {
            onEvent(MuscleDeepDiveUiEvent.UpdateSubRegionPct(input.subRegion, it))
          },
          label = { Text(text = "${input.label} (%)") },
          isError = input.fieldError != null,
          supportingText = input.fieldError?.let { err -> { Text(text = err) } },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("datalab_deepdive_subregion_input_${input.subRegion.name}"),
        )
      }

      Text(
        text = "Total: ${String.format(java.util.Locale.US, "%.1f", editor.totalPct)}% / 100%",
        modifier = Modifier.testTag("datalab_deepdive_subregion_total"),
      )

      editor.sumError?.let { err ->
        Text(
          text = err,
          modifier = Modifier.testTag("datalab_deepdive_subregion_sum_error"),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = { onEvent(MuscleDeepDiveUiEvent.ResetSubRegionTargetsToDefaults) },
          enabled = !isSubmitting,
          modifier = Modifier.testTag("datalab_deepdive_subregion_reset"),
        ) {
          Text(text = "Reset to Defaults")
        }
        TextButton(
          onClick = { onEvent(MuscleDeepDiveUiEvent.CloseSubRegionEditor) },
          modifier = Modifier.testTag("datalab_deepdive_subregion_cancel"),
        ) {
          Text(text = "Cancel")
        }
        Button(
          onClick = { onEvent(MuscleDeepDiveUiEvent.SaveSubRegionTargets) },
          enabled = editor.canSave && !isSubmitting,
          modifier = Modifier.testTag("datalab_deepdive_subregion_save"),
        ) {
          Text(text = "Save")
        }
      }
    }
  }
}
