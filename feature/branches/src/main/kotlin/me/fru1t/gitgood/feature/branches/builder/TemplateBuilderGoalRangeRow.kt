package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.components.FlankedNumericStepper
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun ReactiveGoalRangeRow(
  item: TemplateBuilderItemUi,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val isDuration = item.reactiveDimension == ReactiveDimension.DURATION
  val hasRangeError = item.reactiveRangeError != null
  val rowLabel = when (item.reactiveDimension) {
    ReactiveDimension.REPS -> "Reps"
    ReactiveDimension.DURATION -> "Time"
    ReactiveDimension.DISTANCE -> "Dist (m)"
    ReactiveDimension.CYCLES -> "Cycles"
  }
  val (minFoldedLabel, maxFoldedLabel) = when (item.reactiveDimension) {
    ReactiveDimension.REPS -> "MIN REPS" to "MAX REPS"
    ReactiveDimension.DURATION -> "MIN (MM:SS)" to "MAX (MM:SS)"
    ReactiveDimension.DISTANCE -> "MIN DIST (M)" to "MAX DIST (M)"
    ReactiveDimension.CYCLES -> "MIN CYCLES" to "MAX CYCLES"
  }
  val onMinChange: (String) -> Unit = { onEvent(TemplateBuilderUiEvent.ItemReactiveMinChanged(item.localId, it)) }
  val onMaxChange: (String) -> Unit = { onEvent(TemplateBuilderUiEvent.ItemReactiveMaxChanged(item.localId, it)) }

  val singleLineMinWidth = if (isDuration) 396.dp else 326.dp

  BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
    if (maxWidth > singleLineMinWidth) {
      val maxInputWidth = if (isDuration) 58.dp else 44.dp
      val minInputWidth = if (isDuration) 46.dp else 32.dp
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = rowLabel,
          style = typography.bodyMd.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
          color = colors.inkSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ReactiveGoalStepper(
            value = item.reactiveGoalMinText,
            reactiveDimension = item.reactiveDimension,
            hasError = hasRangeError,
            label = null,
            inputMinWidth = minInputWidth,
            inputMaxWidth = maxInputWidth,
            fillCenterSpace = false,
            tagPrefix = "template_builder_min_reps",
            localId = item.localId,
            onValueChange = onMinChange,
          )
          Text(text = "–", style = typography.monoLabelSm, color = colors.inkMuted)
          ReactiveGoalStepper(
            value = item.reactiveGoalMaxText,
            reactiveDimension = item.reactiveDimension,
            hasError = hasRangeError,
            label = null,
            inputMinWidth = minInputWidth,
            inputMaxWidth = maxInputWidth,
            fillCenterSpace = false,
            tagPrefix = "template_builder_max_reps",
            localId = item.localId,
            onValueChange = onMaxChange,
          )
        }
      }
    } else {
      val maxInputWidth = if (isDuration) 62.dp else 44.dp
      val minInputWidth = if (isDuration) 44.dp else 32.dp
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ReactiveGoalStepper(
          value = item.reactiveGoalMinText,
          reactiveDimension = item.reactiveDimension,
          hasError = hasRangeError,
          label = minFoldedLabel,
          inputMinWidth = minInputWidth,
          inputMaxWidth = maxInputWidth,
          fillCenterSpace = true,
          tagPrefix = "template_builder_min_reps",
          localId = item.localId,
          onValueChange = onMinChange,
          modifier = Modifier.weight(1f),
        )
        ReactiveGoalStepper(
          value = item.reactiveGoalMaxText,
          reactiveDimension = item.reactiveDimension,
          hasError = hasRangeError,
          label = maxFoldedLabel,
          inputMinWidth = minInputWidth,
          inputMaxWidth = maxInputWidth,
          fillCenterSpace = true,
          tagPrefix = "template_builder_max_reps",
          localId = item.localId,
          onValueChange = onMaxChange,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun ReactiveGoalStepper(
  value: String,
  reactiveDimension: ReactiveDimension,
  hasError: Boolean,
  label: String?,
  inputMinWidth: Dp,
  inputMaxWidth: Dp,
  fillCenterSpace: Boolean,
  tagPrefix: String,
  localId: String,
  onValueChange: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val typography = GitGoodTheme.typography
  val isDuration = reactiveDimension == ReactiveDimension.DURATION
  FlankedNumericStepper(
    value = value,
    onValueChange = onValueChange,
    onDecrement = { onValueChange(stepReactiveGoalText(value, reactiveDimension, -1)) },
    onIncrement = { onValueChange(stepReactiveGoalText(value, reactiveDimension, 1)) },
    label = label,
    decrementLabel = if (isDuration) "−5s" else "−",
    incrementLabel = if (isDuration) "+5s" else "+",
    decrementEnabled = canStepDownReactiveGoal(value, reactiveDimension),
    keyboardType = if (isDuration) KeyboardType.Text else KeyboardType.Number,
    allowColonTime = isDuration,
    isError = hasError,
    compact = true,
    buttonSize = 40.dp,
    inputMinWidth = inputMinWidth,
    inputMaxWidth = inputMaxWidth,
    fillCenterSpace = fillCenterSpace,
    inputTextStyle = typography.monoTitleMd.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold),
    buttonTextStyle = typography.monoTitleMd.copy(
      fontSize = if (isDuration) 13.sp else 16.sp,
      fontWeight = FontWeight.ExtraBold,
    ),
    minusTestTag = "${tagPrefix}_minus_${localId}",
    plusTestTag = "${tagPrefix}_plus_${localId}",
    inputTestTag = "${tagPrefix}_${localId}",
    modifier = modifier,
  )
}

internal fun stepReactiveGoalText(
  currentText: String,
  reactive: ReactiveDimension,
  deltaSteps: Int,
): String = if (reactive == ReactiveDimension.DURATION) {
  val currentSec = NumpadValidator.parseDurationSeconds(currentText.trim())?.toInt() ?: 60
  val nextSec = (currentSec + deltaSteps * 5).coerceAtLeast(5)
  UnitFormatters.formatDuration(nextSec)
} else {
  val currentVal = currentText.trim().toIntOrNull() ?: 1
  (currentVal + deltaSteps).coerceAtLeast(1).toString()
}

private fun canStepDownReactiveGoal(
  currentText: String,
  reactive: ReactiveDimension,
): Boolean = if (reactive == ReactiveDimension.DURATION) {
  (NumpadValidator.parseDurationSeconds(currentText.trim()) ?: 0L) > 5L
} else {
  (currentText.trim().toIntOrNull() ?: 0) > 1
}
