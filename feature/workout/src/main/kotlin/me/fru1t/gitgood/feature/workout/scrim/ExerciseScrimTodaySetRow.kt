package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.HoldFillButton
import me.fru1t.gitgood.core.ui.components.SetAttributePills
import me.fru1t.gitgood.core.ui.components.WorkoutSetMetricPair
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * View 8 set row matching `ActiveWorkoutSetRow` / `CompletedWorkoutSetRow` without a `⋮` menu
 * (ADR-017), exposing inline Note + Delete controls and TalkBack `customActions` parity.
 */
@Composable
internal fun ScrimTodaySetRow(
  setUi: ScrimTodaySetUi,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val isPr = setUi.isPrFlagged
  val isCompleted = setUi.isCompleted

  val rowShape = RoundedCornerShape(if (isCompleted) GitGoodRadii.sm else GitGoodRadii.md)
  val containerColor = when {
    isCompleted -> colors.completed
    isPr -> colors.legendarySoftFill
    else -> colors.card
  }
  val borderStroke = when {
    isCompleted -> BorderStroke(1.dp, colors.border.copy(alpha = 0.65f))
    isPr -> BorderStroke(1.dp, colors.legendarySoftBorder)
    else -> BorderStroke(1.dp, colors.border)
  }

  val talkBackActions = buildScrimSetRowTalkBackActions(setUi, onEvent)

  Surface(
    shape = rowShape,
    color = containerColor,
    contentColor = if (isCompleted) colors.inkSecondary else colors.inkPrimary,
    border = borderStroke,
    modifier = modifier
      .fillMaxWidth()
      .semantics { customActions = talkBackActions }
      .testTag("scrim_set_row_${setUi.setId}"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = if (isCompleted) 8.dp else 10.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      ScrimSetRowMetaStrip(setUi = setUi, onEvent = onEvent)

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        WorkoutSetMetricPair(
          anchorValue = setUi.anchorValueText,
          anchorUnit = setUi.anchorUnitText,
          reactiveValue = setUi.reactiveValueText,
          reactiveUnit = setUi.reactiveUnitText,
          isAnchorPinned = setUi.isAnchorPinned,
          isReactivePinned = setUi.isReactivePinned,
          isUnilateralSplit = setUi.isUnilateralSplit,
          isTooLightReactive = setUi.isTooLightReactive,
          isDimmed = isCompleted,
          anchorModifier = Modifier.testTag("scrim_set_${setUi.setId}_anchor_metric"),
          reactiveModifier = Modifier.testTag("scrim_set_${setUi.setId}_reactive_metric"),
          onAnchorClick = {
            onEvent(
              ExerciseScrimUiEvent.OpenMetricEditor(
                setId = setUi.setId,
                focusAnchor = true,
                isCustomAchievedCompletion = false,
              ),
            )
          },
          onReactiveClick = {
            onEvent(
              ExerciseScrimUiEvent.OpenMetricEditor(
                setId = setUi.setId,
                focusAnchor = false,
                isCustomAchievedCompletion = false,
              ),
            )
          },
          onReactiveLongClick = { onEvent(ExerciseScrimUiEvent.ToggleUnilateralSplit(setUi.setId)) },
          modifier = Modifier.weight(1f),
        )

        SetAttributePills(
          attributes = setUi.attributes,
          compact = isCompleted,
          showInactiveWdf = true,
          onClick = { onEvent(ExerciseScrimUiEvent.OpenAttributesPopover(setUi.setId)) },
          modifier = Modifier.testTag("scrim_set_${setUi.setId}_attributes"),
        )

        ScrimSetHoldCompleteButton(setUi = setUi, onEvent = onEvent)
      }

      setUi.note?.let { noteText ->
        Text(
          text = "Note: $noteText",
          style = typography.bodyMd,
          color = colors.inkSecondary,
        )
      }

      setUi.liveAdjustmentLabel?.let { adj ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "✦ Adjust: $adj (${setUi.liveAdjustmentReason.orEmpty()})",
            style = typography.monoLabelSm,
            color = colors.xpHi,
            modifier = Modifier.weight(1f),
          )
          TextButton(
            onClick = { onEvent(ExerciseScrimUiEvent.ApplyLiveAdjustment(setUi.setId)) },
            modifier = Modifier.testTag("scrim_set_apply_adj_${setUi.setId}"),
          ) { Text("Apply", style = typography.bodyMd.copy(fontWeight = FontWeight.Bold), color = colors.commitHi) }
          TextButton(
            onClick = { onEvent(ExerciseScrimUiEvent.DismissLiveAdjustment(setUi.setId)) },
            modifier = Modifier.testTag("scrim_set_dismiss_adj_${setUi.setId}"),
          ) { Text("Dismiss", style = typography.bodyMd, color = colors.inkMuted) }
        }
      }
    }
  }
}

@Composable
private fun ScrimSetHoldCompleteButton(
  setUi: ScrimTodaySetUi,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val isPr = setUi.isPrFlagged

  if (setUi.isCompleted) {
    HoldFillButton(
      onHoldComplete = { onEvent(ExerciseScrimUiEvent.UncompleteSet(setUi.setId)) },
      onShortTap = {
        onEvent(
          ExerciseScrimUiEvent.OpenMetricEditor(
            setId = setUi.setId,
            focusAnchor = false,
            isCustomAchievedCompletion = false,
          ),
        )
      },
      holdDurationMs = 450L,
      resetFillOnComplete = false,
      containerColor = if (isPr) colors.legendarySoftFill else colors.commitSoftFill,
      fillColor = colors.destructive,
      borderColor = if (isPr) colors.legendarySoftBorder else colors.commitSoftBorder,
      contentColor = if (isPr) colors.legendaryHi else colors.commitHi,
      cornerRadius = GitGoodRadii.sm,
      holdActionLabel = "Hold to un-complete set",
      shortTapActionLabel = "Edit completed set",
      modifier = Modifier
        .widthIn(min = 42.dp)
        .height(34.dp)
        .testTag("scrim_set_complete_${setUi.setId}"),
    ) {
      Text(
        text = setUi.achievedBoxLabel,
        style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
        modifier = Modifier.padding(horizontal = 6.dp),
      )
    }
  } else {
    HoldFillButton(
      onHoldComplete = { onEvent(ExerciseScrimUiEvent.CompleteSetAsPlanned(setUi.setId)) },
      onShortTap = {
        onEvent(
          ExerciseScrimUiEvent.OpenMetricEditor(
            setId = setUi.setId,
            focusAnchor = false,
            isCustomAchievedCompletion = true,
          ),
        )
      },
      holdDurationMs = 450L,
      resetFillOnComplete = false,
      containerColor = if (isPr) colors.legendarySoftFill else colors.interactive,
      fillColor = if (isPr) colors.legendary else colors.commit,
      borderColor = if (isPr) colors.legendary else colors.borderStrong,
      contentColor = if (isPr) colors.legendaryHi else colors.inkPrimary,
      cornerRadius = GitGoodRadii.sm,
      holdActionLabel = "Complete set as planned",
      shortTapActionLabel = "Custom achieved entry",
      modifier = Modifier
        .widthIn(min = 48.dp)
        .height(42.dp)
        .testTag("scrim_set_complete_${setUi.setId}"),
    ) {
      Text(
        text = setUi.achievedBoxLabel,
        style = typography.monoTitleMd.copy(fontWeight = FontWeight.ExtraBold),
        modifier = Modifier.padding(horizontal = 8.dp),
      )
    }
  }
}
