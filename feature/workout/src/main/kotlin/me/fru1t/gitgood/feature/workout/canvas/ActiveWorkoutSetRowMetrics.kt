package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Planned set-row metric pair with implicit pin amber dots, inline attributes, eff-load, tier-0 hint, and note. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SetRowMetricsAndMetaColumn(
  set: ActiveDraftSetItem,
  exercise: ActiveDraftExerciseItem,
  unitSystem: UnitSystem,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .testTag("workout_set_${set.setId}_anchor_metric")
          .clickable {
            onEvent(ActiveWorkoutUiEvent.OpenInlineMetricEditor(set.setId, focusAnchor = true))
          },
      ) {
        Text(
          text = ActiveWorkoutUiMapper.formatAnchorText(set, exercise),
          style = typography.monoTitleMd,
          color = colors.inkPrimary,
        )
        if (set.isAnchorPinned) {
          Box(
            modifier = Modifier
              .size(5.dp)
              .clip(CircleShape)
              .background(colors.legendary)
              .testTag("workout_set_${set.setId}_anchor_pin_dot"),
          )
        }
      }

      Text(text = "×", style = typography.monoBodyMd, color = colors.inkMuted)

      Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .testTag("workout_set_${set.setId}_reactive_metric")
          .combinedClickable(
            onClick = {
              onEvent(ActiveWorkoutUiEvent.OpenInlineMetricEditor(set.setId, focusAnchor = false))
            },
            onLongClick = { onEvent(ActiveWorkoutUiEvent.ToggleUnilateralSplit(set.setId)) },
          ),
      ) {
        Text(
          text = ActiveWorkoutUiMapper.formatReactiveText(set, exercise),
          style = typography.monoTitleMd,
          color = colors.inkPrimary,
        )
        if (set.isReactivePinned) {
          Box(
            modifier = Modifier
              .size(5.dp)
              .clip(CircleShape)
              .background(colors.legendary)
              .testTag("workout_set_${set.setId}_reactive_pin_dot"),
          )
        }
      }
    }

    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      SetInlineAttributePills(
        set = set,
        onClick = { onEvent(ActiveWorkoutUiEvent.OpenAttributesPopover(set.setId)) },
      )
      val effText = ActiveWorkoutUiMapper.formatEffectiveLoadPreview(
        effectiveLoadPreviewSi = set.effectiveLoadPreviewSi,
        unitSystem = unitSystem,
        anchorDimension = exercise.measurementProfile.anchorDimension,
      )
      if (effText != null) {
        Text(
          text = effText,
          style = typography.monoMicro,
          color = colors.inkMuted,
          modifier = Modifier.testTag("workout_set_${set.setId}_eff_load"),
        )
      }
    }

    if (!set.isCompleted && set.predictionTier == 0 && set.plannedAnchor == null) {
      Text(
        text = "No baseline yet — log Set 1 to calibrate",
        style = typography.labelSm,
        color = colors.inkSecondary,
        modifier = Modifier.testTag("workout_set_${set.setId}_tier0_hint"),
      )
    }

    if (!set.note.isNullOrBlank()) {
      Text(
        text = "Note: ${set.note}",
        style = typography.labelSm,
        color = colors.inkSecondary,
        modifier = Modifier
          .testTag("workout_set_${set.setId}_note")
          .clickable { onEvent(ActiveWorkoutUiEvent.OpenNoteEditor(set.setId)) },
      )
    }
  }
}
