package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.components.FlankedNumericStepper
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.workout.canvas.ActiveWorkoutFormatters

/** Pre-lock Effort Reactive Range `[−] min [+] – [−] max [+]` section for View 7 (`MetricEditor`). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SetMetricReactiveRangeSection(
  state: SetEntryOverlayState.MetricEditor,
  reactiveMinText: String,
  reactiveMaxText: String,
  isReactiveManual: Boolean,
  isTier0Uncalibrated: Boolean,
  effortPreviewLine: String?,
  onMinChange: (String) -> Unit,
  onMaxChange: (String) -> Unit,
  onSelectReactiveEffort: () -> Unit,
  onSelectReactiveManual: () -> Unit,
  onToggleLrSplit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val isDuration = state.reactiveDimension == ReactiveDimension.DURATION
  val baseTitle = when (state.reactiveDimension) {
    ReactiveDimension.REPS -> "REPS"
    ReactiveDimension.DURATION -> "DURATION (MM:SS)"
    ReactiveDimension.DISTANCE -> "DISTANCE (M)"
    ReactiveDimension.CYCLES -> "CYCLES"
  }
  val headerTitle = if (state.isUnilateralSplit) "L/R ${state.reactiveUnitLabel.uppercase()} RANGE" else "$baseTitle RANGE"
  val (minLabel, maxLabel) = when (state.reactiveDimension) {
    ReactiveDimension.REPS -> "MIN REPS" to "MAX REPS"
    ReactiveDimension.DURATION -> "MIN (MM:SS)" to "MAX (MM:SS)"
    ReactiveDimension.DISTANCE -> "MIN DIST (M)" to "MAX DIST (M)"
    ReactiveDimension.CYCLES -> "MIN CYCLES" to "MAX CYCLES"
  }
  val parsedMin = SetEntryValidator.parseReactiveValue(reactiveMinText, state.reactiveDimension)
  val parsedMax = SetEntryValidator.parseReactiveValue(reactiveMaxText, state.reactiveDimension)
  val hasRangeError = parsedMin == null || parsedMin < 1 || parsedMax == null || parsedMax < 1 || parsedMin > parsedMax

  ObsidianCard(
    modifier = modifier.fillMaxWidth().testTag("entry_reactive_range_card"),
    containerColor = colors.card,
    borderColor = colors.border,
    borderWidth = 1.dp,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = headerTitle,
          style = typography.monoLabelSm.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
          color = colors.inkSecondary,
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          MetricEffortStatusBadge(
            isCompleted = state.isCompleted,
            isTier0Uncalibrated = isTier0Uncalibrated,
            isManual = isReactiveManual,
            onSelectEffort = onSelectReactiveEffort,
            onSelectManual = onSelectReactiveManual,
            tagPrefix = "entry_reactive",
            isWarmup = state.isWarmup,
            showNoBaselineWhenTier0 = false,
          )
          if (state.supportsLrSplit) {
            SmallChipButton(
              label = if (state.isUnilateralSplit) "Single" else "L/R Split",
              onClick = onToggleLrSplit,
              modifier = Modifier.testTag("entry_lr_split_toggle"),
            )
          }
        }
      }

      val singleLineMinWidth = if (isDuration) 396.dp else 326.dp
      BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        if (maxWidth > singleLineMinWidth) {
          val maxInputWidth = if (isDuration) 58.dp else 44.dp
          val minInputWidth = if (isDuration) 46.dp else 32.dp
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RangeStepperField(
              value = reactiveMinText,
              reactiveDimension = state.reactiveDimension,
              hasError = hasRangeError,
              label = null,
              inputMinWidth = minInputWidth,
              inputMaxWidth = maxInputWidth,
              fillCenterSpace = false,
              tagBase = "entry_reactive_min",
              onValueChange = onMinChange,
            )
            Text(
              text = " – ",
              style = typography.monoTitleMd,
              color = colors.inkMuted,
            )
            RangeStepperField(
              value = reactiveMaxText,
              reactiveDimension = state.reactiveDimension,
              hasError = hasRangeError,
              label = null,
              inputMinWidth = minInputWidth,
              inputMaxWidth = maxInputWidth,
              fillCenterSpace = false,
              tagBase = "entry_reactive_max",
              onValueChange = onMaxChange,
            )
          }
        } else {
          val maxInputWidth = if (isDuration) 62.dp else 44.dp
          val minInputWidth = if (isDuration) 44.dp else 32.dp
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            RangeStepperField(
              value = reactiveMinText,
              reactiveDimension = state.reactiveDimension,
              hasError = hasRangeError,
              label = minLabel,
              inputMinWidth = minInputWidth,
              inputMaxWidth = maxInputWidth,
              fillCenterSpace = true,
              tagBase = "entry_reactive_min",
              onValueChange = onMinChange,
              modifier = Modifier.weight(1f),
            )
            RangeStepperField(
              value = reactiveMaxText,
              reactiveDimension = state.reactiveDimension,
              hasError = hasRangeError,
              label = maxLabel,
              inputMinWidth = minInputWidth,
              inputMaxWidth = maxInputWidth,
              fillCenterSpace = true,
              tagBase = "entry_reactive_max",
              onValueChange = onMaxChange,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      if (effortPreviewLine != null) {
        Text(
          text = effortPreviewLine,
          style = typography.monoLabelSm,
          color = colors.inkSecondary,
          modifier = Modifier.testTag("entry_reactive_effort_preview"),
        )
      }
    }
  }
}

@Composable
private fun RangeStepperField(
  value: String,
  reactiveDimension: ReactiveDimension,
  hasError: Boolean,
  label: String?,
  inputMinWidth: Dp,
  inputMaxWidth: Dp,
  fillCenterSpace: Boolean,
  tagBase: String,
  onValueChange: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val typography = GitGoodTheme.typography
  val isDuration = reactiveDimension == ReactiveDimension.DURATION
  FlankedNumericStepper(
    value = value,
    onValueChange = onValueChange,
    onDecrement = { onValueChange(stepReactiveRangeText(value, reactiveDimension, -1)) },
    onIncrement = { onValueChange(stepReactiveRangeText(value, reactiveDimension, 1)) },
    label = label,
    decrementLabel = if (isDuration) "−5s" else "−",
    incrementLabel = if (isDuration) "+5s" else "+",
    decrementEnabled = canStepDownRange(value, reactiveDimension),
    keyboardType = if (isDuration) KeyboardType.Text else KeyboardType.Number,
    allowColonTime = isDuration,
    isError = hasError,
    compact = true,
    buttonSize = 36.dp,
    inputMinWidth = inputMinWidth,
    inputMaxWidth = inputMaxWidth,
    fillCenterSpace = fillCenterSpace,
    inputTextStyle = typography.monoTitleMd.copy(fontSize = 17.sp, fontWeight = FontWeight.ExtraBold),
    buttonTextStyle = typography.monoTitleMd.copy(
      fontSize = if (isDuration) 12.sp else 16.sp,
      fontWeight = FontWeight.ExtraBold,
    ),
    minusTestTag = "${tagBase}_minus",
    plusTestTag = "${tagBase}_plus",
    inputTestTag = "${tagBase}_input",
    modifier = modifier,
  )
}

internal fun stepReactiveRangeText(
  currentText: String,
  dimension: ReactiveDimension,
  deltaSteps: Int,
): String = if (dimension == ReactiveDimension.DURATION) {
  val currentSec = NumpadValidator.parseDurationSeconds(currentText.trim())?.toInt() ?: 45
  val nextSec = (currentSec + deltaSteps * 5).coerceAtLeast(5)
  UnitFormatters.formatDuration(nextSec)
} else {
  val currentVal = currentText.trim().toIntOrNull() ?: 1
  (currentVal + deltaSteps).coerceAtLeast(1).toString()
}

private fun canStepDownRange(currentText: String, dimension: ReactiveDimension): Boolean =
  if (dimension == ReactiveDimension.DURATION) {
    (NumpadValidator.parseDurationSeconds(currentText.trim()) ?: 0L) > 5L
  } else {
    (currentText.trim().toIntOrNull() ?: 0) > 1
  }

internal fun formatPreLockEffortPreviewLine(
  state: SetEntryOverlayState.MetricEditor,
  isAnchorManual: Boolean,
  anchorText: String,
  previewAnchorValue: Double?,
  previewReactiveValue: Int?,
  speedUnit: SpeedDisplayUnit,
): String? {
  val isTier0 = state.predictionTier == 0 && state.plannedAnchor == null
  if (isTier0 || state.isCompleted || state.isWarmup) return null
  val anchorVal = if (isAnchorManual) {
    parseAnchorInputValue(anchorText, state.anchorDimension, state.allowNegativeAnchor, speedUnit)
  } else {
    previewAnchorValue ?: state.plannedAnchor
  } ?: return null
  val reactiveVal = previewReactiveValue ?: state.plannedReactive ?: return null
  val anchorStr = when {
    state.isBodyweightRelative && state.anchorDimension == AnchorDimension.WEIGHT ->
      UnitFormatters.formatBodyweightAnchorFull(anchorVal, state.bodyweightFraction, state.stationSnapshot.inputUnit)
        ?: "BW"
    state.anchorDimension == AnchorDimension.SPEED -> UnitFormatters.formatSpeed(anchorVal, speedUnit)
    state.anchorDimension == AnchorDimension.DURATION -> ActiveWorkoutFormatters.formatCompactDuration(anchorVal.roundToInt())
    else -> "${NumpadValidator.formatNumber(anchorVal)} ${state.anchorUnitLabel}".trim()
  }
  val reactiveStr = if (state.reactiveDimension == ReactiveDimension.DURATION) {
    ActiveWorkoutFormatters.formatCompactDuration(reactiveVal)
  } else {
    "$reactiveVal ${state.reactiveUnitLabel}"
  }
  return if (isAnchorManual) {
    "Est. $reactiveStr @ $anchorStr"
  } else {
    "Effort preview: $anchorStr × $reactiveStr"
  }
}
