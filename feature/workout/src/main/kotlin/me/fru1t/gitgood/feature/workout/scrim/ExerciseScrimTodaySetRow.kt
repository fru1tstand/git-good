package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun ScrimTodaySetRow(
  setUi: ScrimTodaySetUi,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  ObsidianCard(
    containerColor = if (setUi.isCompleted) colors.completed else colors.card,
    borderColor = if (setUi.isCompleted) colors.border.copy(alpha = 0.6f) else colors.border,
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    modifier = Modifier.fillMaxWidth().testTag("scrim_set_row_${setUi.setId}"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          val prefix = if (setUi.isCompleted) "✓" else "○"
          Text(
            text = "$prefix #${setUi.displayNumber}: ${setUi.anchorLabel} × ${setUi.reactiveLabel}",
            style = typography.monoBodyMd,
            color = if (setUi.isCompleted) colors.inkSecondary else colors.inkPrimary,
          )
          Text(
            text = "L_eff: ${setUi.effectiveLoadLabel} ${setUi.tagsLabel}".trim(),
            style = typography.monoMicro,
            color = colors.inkMuted,
          )
        }
        Surface(
          onClick = { onEvent(ExerciseScrimUiEvent.ToggleSetComplete(setUi.setId)) },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = if (setUi.isCompleted) colors.commitSoftFill else colors.interactive,
          border = BorderStroke(1.dp, if (setUi.isCompleted) colors.commitSoftBorder else colors.borderStrong),
          modifier = Modifier.testTag("scrim_set_complete_${setUi.setId}"),
        ) {
          Text(
            text = if (setUi.isCompleted) "Undo" else "Done",
            style = typography.monoLabelSm,
            color = if (setUi.isCompleted) colors.commitHi else colors.inkPrimary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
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
      setUi.note?.let { Text("Note: $it", style = typography.labelSm, color = colors.inkSecondary) }
      setUi.liveAdjustmentLabel?.let { adj ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            "✦ Adjust: $adj (${setUi.liveAdjustmentReason.orEmpty()})",
            style = typography.monoLabelSm,
            color = colors.xpHi,
            modifier = Modifier.weight(1f),
          )
          TextButton(
            onClick = { onEvent(ExerciseScrimUiEvent.ApplyLiveAdjustment(setUi.setId)) },
            modifier = Modifier.testTag("scrim_set_apply_adj_${setUi.setId}"),
          ) { Text("Apply", style = typography.monoLabelSm, color = colors.commitHi) }
          TextButton(
            onClick = { onEvent(ExerciseScrimUiEvent.DismissLiveAdjustment(setUi.setId)) },
            modifier = Modifier.testTag("scrim_set_dismiss_adj_${setUi.setId}"),
          ) { Text("Dismiss", style = typography.monoLabelSm, color = colors.inkMuted) }
        }
      }
    }
  }
}
