package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.model.UnitSystem

/**
 * Structural set row supporting press-and-hold completion/un-completion, short-tap custom achieved entry,
 * inline metric & attribute editing, reactive cell hold L/R split, swipe left delete / swipe right swap,
 * row reordering, live adjustment chips, and the mandatory `⋮` overflow menu parity.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ActiveWorkoutSetRow(
  sectionId: String,
  set: ActiveDraftSetItem,
  exercise: ActiveDraftExerciseItem,
  isSupersetGroup: Boolean,
  unitSystem: UnitSystem,
  canMoveUp: Boolean,
  canMoveDown: Boolean,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val dismissState = rememberSwipeToDismissBoxState()
  LaunchedEffect(dismissState.currentValue) {
    when (dismissState.currentValue) {
      SwipeToDismissBoxValue.EndToStart -> {
        onEvent(ActiveWorkoutUiEvent.DeleteSet(set.setId))
        dismissState.snapTo(SwipeToDismissBoxValue.Settled)
      }
      SwipeToDismissBoxValue.StartToEnd -> {
        onEvent(ActiveWorkoutUiEvent.SwapSetClicked(set.setId))
        dismissState.snapTo(SwipeToDismissBoxValue.Settled)
      }
      SwipeToDismissBoxValue.Settled -> Unit
    }
  }

  SwipeToDismissBox(
    state = dismissState,
    modifier = modifier.testTag("workout_set_${set.setId}"),
    backgroundContent = {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = "⇄ Swap")
        Text(text = "🗑 Delete")
      }
    },
  ) {
    Surface(
      tonalElevation = if (set.isCompleted) 0.dp else 1.dp,
      modifier = Modifier
        .fillMaxWidth()
        .alpha(if (set.isCompleted) 0.65f else 1f),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        if (isSupersetGroup) {
          Text(
            text = set.exerciseCanonicalName,
            modifier = Modifier.testTag("workout_set_${set.setId}_superset_label"),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.testTag("workout_set_${set.setId}_drag_handle"),
          ) {
            Text(text = "≡")
            Row {
              if (canMoveUp) {
                TextButton(
                  onClick = { onEvent(ActiveWorkoutUiEvent.MoveSetRow(sectionId, set.setId, -1)) },
                  modifier = Modifier.testTag("workout_set_${set.setId}_move_up"),
                ) { Text("↑") }
              }
              if (canMoveDown) {
                TextButton(
                  onClick = { onEvent(ActiveWorkoutUiEvent.MoveSetRow(sectionId, set.setId, 1)) },
                  modifier = Modifier.testTag("workout_set_${set.setId}_move_down"),
                ) { Text("↓") }
              }
            }
          }

          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = ActiveWorkoutUiMapper.formatAnchorText(set, exercise),
                modifier = Modifier
                  .testTag("workout_set_${set.setId}_anchor_metric")
                  .clickable {
                    onEvent(ActiveWorkoutUiEvent.OpenInlineMetricEditor(set.setId, focusAnchor = true))
                  },
              )
              Text(text = "×")
              Text(
                text = ActiveWorkoutUiMapper.formatReactiveText(set, exercise),
                modifier = Modifier
                  .testTag("workout_set_${set.setId}_reactive_metric")
                  .combinedClickable(
                    onClick = {
                      onEvent(ActiveWorkoutUiEvent.OpenInlineMetricEditor(set.setId, focusAnchor = false))
                    },
                    onLongClick = { onEvent(ActiveWorkoutUiEvent.ToggleUnilateralSplit(set.setId)) },
                  ),
              )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              val effText = ActiveWorkoutUiMapper.formatEffectiveLoadPreview(
                effectiveLoadPreviewSi = set.effectiveLoadPreviewSi,
                unitSystem = unitSystem,
                anchorDimension = exercise.measurementProfile.anchorDimension,
              )
              if (effText != null) {
                Text(
                  text = effText,
                  modifier = Modifier.testTag("workout_set_${set.setId}_eff_load"),
                )
              }
              Text(
                text = ActiveWorkoutUiMapper.formatAttributeTags(set),
                modifier = Modifier
                  .testTag("workout_set_${set.setId}_attributes")
                  .clickable { onEvent(ActiveWorkoutUiEvent.OpenAttributesPopover(set.setId)) },
              )
              if (set.isPrFlagged) {
                Text(text = "PR", modifier = Modifier.testTag("workout_set_${set.setId}_pr_badge"))
              }
              if (set.wasSwapped) {
                Text(text = "Swapped", modifier = Modifier.testTag("workout_set_${set.setId}_swapped_badge"))
              }
            }

            if (!set.isCompleted && set.predictionTier == 0 && set.plannedAnchor == null) {
              Text(
                text = "No baseline yet — log Set 1 to calibrate",
                modifier = Modifier.testTag("workout_set_${set.setId}_tier0_hint"),
              )
            }

            if (!set.note.isNullOrBlank()) {
              Text(
                text = "Note: ${set.note}",
                modifier = Modifier
                  .testTag("workout_set_${set.setId}_note")
                  .clickable { onEvent(ActiveWorkoutUiEvent.OpenNoteEditor(set.setId)) },
              )
            }
          }

          Surface(
            tonalElevation = 2.dp,
            modifier = Modifier
              .testTag("workout_set_${set.setId}_complete_box")
              .combinedClickable(
                onClick = {
                  if (set.isCompleted) {
                    onEvent(ActiveWorkoutUiEvent.OpenInlineMetricEditor(set.setId, focusAnchor = false))
                  } else {
                    onEvent(ActiveWorkoutUiEvent.OpenCustomAchievedEntry(set.setId))
                  }
                },
                onLongClick = {
                  if (set.isCompleted) {
                    onEvent(ActiveWorkoutUiEvent.UncompleteSet(set.setId))
                  } else {
                    onEvent(ActiveWorkoutUiEvent.CompleteSetAsPlanned(set.setId))
                  }
                },
              ),
          ) {
            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
              Text(text = ActiveWorkoutUiMapper.formatAchievedBoxLabel(set))
            }
          }

          SetRowOverflowMenu(set = set, onEvent = onEvent)
        }

        val chip = set.liveAdjustmentChip
        if (chip != null && !set.isCompleted) {
          SetRowLiveAdjustmentChip(
            setId = set.setId,
            chip = chip,
            exercise = exercise,
            set = set,
            onEvent = onEvent,
          )
        }
      }
    }
  }
}
