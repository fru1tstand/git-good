package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.LiveAdjustmentChip
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiMapper

/** Non-destructive 1-tap Live Adjustment suggestion chip surfaced on planned rows. */
@Composable
fun SetRowLiveAdjustmentChip(
  setId: String,
  chip: LiveAdjustmentChip,
  exercise: ActiveDraftExerciseItem,
  set: ActiveDraftSetItem,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val unit = SetEntryUiMapper.anchorUnitLabel(
    exercise.measurementProfile.anchorDimension,
    set.stationSnapshot.inputUnit,
  )
  val reactiveLabel = if (chip.suggestedReactive > 30) "∞" else chip.suggestedReactive.toString()
  Row(
    modifier = modifier
      .fillMaxWidth()
      .testTag("workout_set_${setId}_live_chip"),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    OutlinedButton(
      onClick = { onEvent(ActiveWorkoutUiEvent.ApplyLiveAdjustmentChip(setId)) },
      modifier = Modifier
        .weight(1f)
        .testTag("workout_set_${setId}_live_chip_apply"),
    ) {
      Text(
        "Adjust: ${NumpadValidator.formatNumber(chip.suggestedAnchor)} $unit × $reactiveLabel (${chip.reason})",
      )
    }
    TextButton(
      onClick = { onEvent(ActiveWorkoutUiEvent.DismissLiveAdjustmentChip(setId)) },
      modifier = Modifier.testTag("workout_set_${setId}_live_chip_dismiss"),
    ) {
      Text("Dismiss")
    }
  }
}

/** Mandatory `⋮` accessibility fallback menu giving 1-tap parity for every set-row gesture. */
@Composable
fun SetRowOverflowMenu(
  set: ActiveDraftSetItem,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val actions = listOf(
    OverflowMenuAction(
      id = "complete_toggle",
      label = if (set.isCompleted) "Un-Complete" else "Complete As-Planned",
    ),
    OverflowMenuAction(id = "edit_metrics", label = "Edit Metrics"),
    OverflowMenuAction(id = "attributes", label = "Attributes"),
    OverflowMenuAction(id = "note", label = "Add/Edit Note"),
    OverflowMenuAction(
      id = "split_lr",
      label = if (set.isUnilateralSplit) "Unsplit L/R" else "Split L/R",
    ),
    OverflowMenuAction(id = "swap", label = "Swap"),
    OverflowMenuAction(id = "delete", label = "Delete", isDestructive = true),
  )

  RowOverflowFallbackMenu(
    actions = actions,
    tagPrefix = "workout_set_${set.setId}",
    modifier = modifier,
    onActionClick = { action ->
      when (action.id) {
        "complete_toggle" -> if (set.isCompleted) {
          onEvent(ActiveWorkoutUiEvent.UncompleteSet(set.setId))
        } else {
          onEvent(ActiveWorkoutUiEvent.CompleteSetAsPlanned(set.setId))
        }
        "edit_metrics" -> onEvent(ActiveWorkoutUiEvent.OpenInlineMetricEditor(set.setId))
        "attributes" -> onEvent(ActiveWorkoutUiEvent.OpenAttributesPopover(set.setId))
        "note" -> onEvent(ActiveWorkoutUiEvent.OpenNoteEditor(set.setId))
        "split_lr" -> onEvent(ActiveWorkoutUiEvent.ToggleUnilateralSplit(set.setId))
        "swap" -> onEvent(ActiveWorkoutUiEvent.SwapSetClicked(set.setId))
        "delete" -> onEvent(ActiveWorkoutUiEvent.DeleteSet(set.setId))
      }
    },
  )
}
