package me.fru1t.gitgood.feature.workout.scrim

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
import androidx.compose.material3.HorizontalDivider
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
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScrimSetBuilderSection(
  content: ExerciseScrimContent,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth().testTag("scrim_set_builder"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text("Set Builder")

    if (content.missingBodyweight) {
      OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("scrim_missing_bw_banner")) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Bodyweight missing for relative load.", modifier = Modifier.weight(1f))
          Button(
            onClick = { onEvent(ExerciseScrimUiEvent.OpenQuickBodyweight) },
            modifier = Modifier.testTag("scrim_log_bodyweight_button"),
          ) { Text("Log Bodyweight") }
        }
      }
    } else if (content.isBodyweightRelative && content.bwEffLabel != null) {
      Text("Bodyweight_eff: ${content.bwEffLabel}", modifier = Modifier.testTag("scrim_bw_eff_label"))
    }

    if (content.showTier0Notice) {
      Text(
        text = "No baseline yet — log Set 1 to calibrate",
        modifier = Modifier.testTag("scrim_tier0_notice"),
      )
    }

    content.todaySets.forEach { setUi ->
      ScrimTodaySetRow(setUi = setUi, onEvent = onEvent)
    }

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.testTag("scrim_quick_add_row"),
    ) {
      content.quickAddPills.filter { it.visible }.forEach { pill ->
        OutlinedButton(
          onClick = { onEvent(ExerciseScrimUiEvent.QuickAddClicked(pill.type)) },
          enabled = pill.enabled,
          modifier = Modifier.testTag("scrim_quick_add_${pill.type.name}"),
        ) { Text("${pill.label} (${pill.previewSummary})") }
      }
    }

    HorizontalDivider()

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = content.manualAnchorInput,
        onValueChange = { onEvent(ExerciseScrimUiEvent.ManualAnchorChanged(it)) },
        label = { Text("Load (${content.stationSnapshot.inputUnit.name})") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.weight(1f).testTag("scrim_manual_anchor_input"),
      )
      OutlinedTextField(
        value = content.manualReactiveInput,
        onValueChange = { onEvent(ExerciseScrimUiEvent.ManualReactiveChanged(it)) },
        label = { Text("Reps / Target") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.weight(1f).testTag("scrim_manual_reactive_input"),
      )
    }

    content.manualInputError?.let {
      Text(text = it, modifier = Modifier.testTag("scrim_manual_input_error"))
    }

    OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("scrim_ghost_preview")) {
      Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "Ghost: ${content.ghostPreview.suggestedTargetLabel} · Overload: ${content.ghostPreview.overloadDeltaLabel}",
          modifier = Modifier.testTag("scrim_ghost_summary"),
        )
        Text(
          text = "${content.ghostPreview.tierLabel} · Fatigue ${content.ghostPreview.fatigueLabel}",
          modifier = Modifier.testTag("scrim_ghost_meta"),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
          checked = content.manualWarmupChecked,
          onCheckedChange = { onEvent(ExerciseScrimUiEvent.ManualWarmupToggled(it)) },
          modifier = Modifier.testTag("scrim_manual_warmup_checkbox"),
        )
        Text("Warmup")
      }
      Button(
        onClick = { onEvent(ExerciseScrimUiEvent.AddManualSetClicked) },
        enabled = content.isAddSetEnabled,
        modifier = Modifier.testTag("scrim_add_set_button"),
      ) { Text("+ Add Set") }
    }
  }
}

@Composable
private fun ScrimTodaySetRow(
  setUi: ScrimTodaySetUi,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("scrim_set_row_${setUi.setId}")) {
    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          val prefix = if (setUi.isCompleted) "✓" else "○"
          Text("$prefix #${setUi.displayNumber}: ${setUi.anchorLabel} × ${setUi.reactiveLabel}")
          Text("L_eff: ${setUi.effectiveLoadLabel} ${setUi.tagsLabel}".trim())
        }
        TextButton(
          onClick = { onEvent(ExerciseScrimUiEvent.ToggleSetComplete(setUi.setId)) },
          modifier = Modifier.testTag("scrim_set_complete_${setUi.setId}"),
        ) { Text(if (setUi.isCompleted) "Undo" else "Done") }
        RowOverflowFallbackMenu(
          actions = listOf(
            OverflowMenuAction("edit", "Edit Metrics"),
            OverflowMenuAction("warmup", if (setUi.isWarmup) "Remove Warmup" else "Mark Warmup"),
            OverflowMenuAction("dropset", if (setUi.isDropSet) "Remove Drop Set" else "Mark Drop Set"),
            OverflowMenuAction("failure", if (setUi.isFailure) "Remove Failure" else "Mark Failure"),
            OverflowMenuAction("finisher", if (setUi.isFinisher) "Remove Finisher" else "Mark Finisher"),
            OverflowMenuAction("restpause", if (setUi.isRestPause) "Remove Rest-Pause" else "Mark Rest-Pause"),
            OverflowMenuAction("split", "Unilateral L/R Split"),
            OverflowMenuAction("note", "Edit Note"),
            OverflowMenuAction("swap", "Smart Swap"),
            OverflowMenuAction("delete", "Delete Set", isDestructive = true),
          ),
          onActionClick = { action ->
            when (action.id) {
              "edit" -> onEvent(ExerciseScrimUiEvent.OpenEditSetMetrics(setUi.setId))
              "warmup" -> onEvent(ExerciseScrimUiEvent.ToggleSetAttribute(setUi.setId, SetAttribute.WARMUP))
              "dropset" -> onEvent(ExerciseScrimUiEvent.ToggleSetAttribute(setUi.setId, SetAttribute.DROP_SET))
              "failure" -> onEvent(ExerciseScrimUiEvent.ToggleSetAttribute(setUi.setId, SetAttribute.FAILURE))
              "finisher" -> onEvent(ExerciseScrimUiEvent.ToggleSetAttribute(setUi.setId, SetAttribute.FINISHER))
              "restpause" -> onEvent(ExerciseScrimUiEvent.ToggleSetAttribute(setUi.setId, SetAttribute.REST_PAUSE))
              "split" -> onEvent(ExerciseScrimUiEvent.OpenSetSplitDialog(setUi.setId))
              "note" -> onEvent(ExerciseScrimUiEvent.OpenSetNoteDialog(setUi.setId))
              "swap" -> onEvent(ExerciseScrimUiEvent.OpenSmartSwap(setUi.setId))
              "delete" -> onEvent(ExerciseScrimUiEvent.DeleteSet(setUi.setId))
            }
          },
          tagPrefix = "scrim_set_${setUi.setId}",
        )
      }
      setUi.note?.let { Text("Note: $it") }
      setUi.liveAdjustmentLabel?.let { adj ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Adjust: $adj (${setUi.liveAdjustmentReason.orEmpty()})", modifier = Modifier.weight(1f))
          TextButton(
            onClick = { onEvent(ExerciseScrimUiEvent.ApplyLiveAdjustment(setUi.setId)) },
            modifier = Modifier.testTag("scrim_set_apply_adj_${setUi.setId}"),
          ) { Text("Apply") }
          TextButton(
            onClick = { onEvent(ExerciseScrimUiEvent.DismissLiveAdjustment(setUi.setId)) },
            modifier = Modifier.testTag("scrim_set_dismiss_adj_${setUi.setId}"),
          ) { Text("Dismiss") }
        }
      }
    }
  }
}
