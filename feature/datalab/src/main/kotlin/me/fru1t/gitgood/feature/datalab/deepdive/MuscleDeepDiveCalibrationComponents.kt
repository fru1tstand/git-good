package me.fru1t.gitgood.feature.datalab.deepdive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.MathFormulaText

@Composable
internal fun CalibrationInspectorBody(
  inspector: CalibrationInspectorUi,
  isSubmitting: Boolean,
  onEvent: (MuscleDeepDiveUiEvent) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("datalab_deepdive_calibration_body"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(text = "MSI (${inspector.unitClass.name}): ${inspector.msiLabel ?: "Not calibrated"}")
    val refLabel = inspector.currentReferenceExerciseName ?: "Auto-selected pending"
    val modeLabel = if (inspector.isManualOverride) "Manual Override" else "Auto (13w +2 hysteresis)"
    Text(text = "Current Reference: $refLabel ($modeLabel)")

    if (inspector.isManualOverride) {
      OutlinedButton(
        onClick = { onEvent(MuscleDeepDiveUiEvent.ClearManualReferenceOverride) },
        enabled = !isSubmitting,
        modifier = Modifier.testTag("datalab_deepdive_inspector_clear_override"),
      ) {
        Text(text = "Clear Manual Override")
      }
    }

    if (inspector.exerciseParams.isEmpty()) {
      Text(text = "No calibrated exercises for this muscle yet.")
    } else {
      inspector.exerciseParams.forEach { row ->
        OutlinedCard(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("datalab_deepdive_calib_row_${row.exerciseId}"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(text = "${row.canonicalName} [${row.pinnedTupleLabel}]")
              MathFormulaText(
                text = "s_{e,m}=${row.semLabel} • k_e=${row.keLabel} • ${row.sessionCount} sessions",
              )
              Text(text = "Confidence: ${row.confidenceLabel} • Clamp ${row.clampLabel}")
            }
            RowOverflowFallbackMenu(
              actions = listOf(
                OverflowMenuAction("set_ref", "Set as Manual Reference", enabled = !isSubmitting),
                OverflowMenuAction("open_detail", "Open Exercise Detail"),
              ),
              onActionClick = { action ->
                when (action.id) {
                  "set_ref" -> onEvent(MuscleDeepDiveUiEvent.SetManualReferenceOverride(row.exerciseId))
                  "open_detail" -> {
                    onEvent(MuscleDeepDiveUiEvent.OpenCalibrationInspector(false))
                    onEvent(MuscleDeepDiveUiEvent.SelectExercise(row.exerciseId))
                  }
                }
              },
              tagPrefix = "datalab_deepdive_calib_row_${row.exerciseId}",
            )
          }
        }
      }
    }
  }
}
