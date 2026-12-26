package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Single-line mock-matched Load × Boxed Reactive metric pair with implicit pin amber dots. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SetRowMetricsRow(
  set: ActiveDraftSetItem,
  exercise: ActiveDraftExerciseItem,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .clip(RoundedCornerShape(GitGoodRadii.sm))
        .clickable {
          onEvent(ActiveWorkoutUiEvent.OpenInlineMetricEditor(set.setId, focusAnchor = true))
        }
        .padding(horizontal = 6.dp, vertical = 4.dp)
        .testTag("workout_set_${set.setId}_anchor_metric"),
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = ActiveWorkoutUiMapper.formatAnchorValueOnly(set),
          style = typography.monoTitleMd.copy(fontWeight = FontWeight.ExtraBold),
          color = if (set.isAnchorPinned) colors.legendaryHi else colors.inkPrimary,
        )
        Text(
          text = ActiveWorkoutUiMapper.formatAnchorUnitOnly(set, exercise),
          style = typography.labelSm.copy(fontSize = 10.sp),
          color = colors.inkMuted,
        )
      }
      if (set.isAnchorPinned) {
        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .size(6.dp)
            .clip(CircleShape)
            .background(colors.legendary)
            .testTag("workout_set_${set.setId}_anchor_pin_dot"),
        )
      }
    }

    Text(text = "×", style = typography.monoBodyMd, color = colors.inkMuted)

    val reactiveContainer = when {
      set.isReactivePinned -> colors.legendarySoftFill
      set.isUnilateralSplit -> colors.interactive
      else -> colors.interactive.copy(alpha = 0.55f)
    }
    val reactiveBorder = when {
      set.isReactivePinned -> colors.legendarySoftBorder
      set.isUnilateralSplit -> colors.xpSoftBorder
      else -> colors.border
    }
    val isTooLight = !set.isCompleted && (set.plannedReactive ?: 0) > 30
    val reactiveInk = when {
      isTooLight -> colors.legendaryHi
      set.isReactivePinned -> colors.legendaryHi
      set.isUnilateralSplit -> colors.xpHi
      else -> colors.inkPrimary
    }

    Surface(
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = reactiveContainer,
      border = BorderStroke(1.dp, reactiveBorder),
      modifier = Modifier
        .defaultMinSize(minWidth = 50.dp)
        .clip(RoundedCornerShape(GitGoodRadii.sm))
        .combinedClickable(
          onClick = {
            onEvent(ActiveWorkoutUiEvent.OpenInlineMetricEditor(set.setId, focusAnchor = false))
          },
          onLongClick = { onEvent(ActiveWorkoutUiEvent.ToggleUnilateralSplit(set.setId)) },
        )
        .testTag("workout_set_${set.setId}_reactive_metric"),
    ) {
      Box(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = ActiveWorkoutUiMapper.formatReactiveValueOnly(set),
            style = typography.monoTitleMd.copy(fontWeight = FontWeight.ExtraBold),
            color = reactiveInk,
          )
          Text(
            text = ActiveWorkoutUiMapper.formatReactiveUnitOnly(set, exercise),
            style = typography.labelSm.copy(fontSize = 10.sp),
            color = if (isTooLight) colors.legendaryHi.copy(alpha = 0.85f) else colors.inkSecondary,
          )
        }
        if (set.isReactivePinned) {
          Box(
            modifier = Modifier
              .align(Alignment.TopEnd)
              .size(6.dp)
              .clip(CircleShape)
              .background(colors.legendary)
              .testTag("workout_set_${set.setId}_reactive_pin_dot"),
          )
        }
      }
    }
  }
}
