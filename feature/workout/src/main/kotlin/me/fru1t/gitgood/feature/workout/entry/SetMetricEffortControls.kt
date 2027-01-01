package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.ui.NumpadValidationResult
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Compact 2-segment `[ Effort | Manual ]` pill toggle (or muted `No baseline` on Tier-0 Anchor).
 * Hidden on completed sets and `[W]` warmup sets (`Q7` & `Q11`).
 */
@Composable
internal fun MetricEffortStatusBadge(
  isCompleted: Boolean,
  isTier0Uncalibrated: Boolean,
  isManual: Boolean,
  onSelectEffort: () -> Unit,
  onSelectManual: () -> Unit,
  tagPrefix: String,
  modifier: Modifier = Modifier,
  isWarmup: Boolean = false,
  showNoBaselineWhenTier0: Boolean = true,
) {
  if (isCompleted || isWarmup) return
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current

  if (isTier0Uncalibrated && showNoBaselineWhenTier0) {
    Surface(
      shape = RoundedCornerShape(GitGoodRadii.full),
      color = colors.interactive,
      border = BorderStroke(1.dp, colors.border),
      modifier = modifier.testTag("${tagPrefix}_no_baseline"),
    ) {
      Text(
        text = "No baseline",
        style = typography.monoMicro.copy(fontWeight = FontWeight.SemiBold),
        color = colors.inkMuted,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
      )
    }
    return
  }

  Surface(
    shape = RoundedCornerShape(GitGoodRadii.full),
    color = colors.canvas.copy(alpha = 0.7f),
    border = BorderStroke(1.dp, colors.borderStrong),
    modifier = modifier.testTag("${tagPrefix}_mode_toggle"),
  ) {
    Row(
      modifier = Modifier.padding(2.dp),
      horizontalArrangement = Arrangement.spacedBy(2.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Surface(
          onClick = {
            focusManager.clearFocus()
            keyboardController?.hide()
            onSelectEffort()
          },
          shape = RoundedCornerShape(GitGoodRadii.full),
          color = if (!isManual) colors.interactive else Color.Transparent,
          modifier = Modifier.heightIn(min = 24.dp).testTag("${tagPrefix}_effort_option"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            GitGoodIcon(
              GitGoodIconType.EFFORT_AUTO,
              contentDescription = null,
              tint = if (!isManual) colors.inkPrimary else colors.inkMuted,
              size = 11.dp,
            )
            Text(
              text = "Effort",
              style = typography.monoMicro.copy(fontWeight = if (!isManual) FontWeight.Bold else FontWeight.SemiBold),
              color = if (!isManual) colors.inkPrimary else colors.inkMuted,
              maxLines = 1,
            )
          }
        }
        Surface(
          onClick = {
            focusManager.clearFocus()
            keyboardController?.hide()
            onSelectManual()
          },
          shape = RoundedCornerShape(GitGoodRadii.full),
          color = if (isManual) colors.xpSoftFill else Color.Transparent,
          modifier = Modifier.heightIn(min = 24.dp).testTag("${tagPrefix}_manual_option"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            GitGoodIcon(
              GitGoodIconType.EFFORT_MANUAL,
              contentDescription = null,
              tint = if (isManual) colors.xpHi else colors.inkMuted,
              size = 11.dp,
            )
            Text(
              text = "Manual",
              style = typography.monoMicro.copy(fontWeight = if (isManual) FontWeight.Bold else FontWeight.SemiBold),
              color = if (isManual) colors.xpHi else colors.inkMuted,
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}

/** Header row for the unilateral `L/R` reactive card matching the single-reactive card header. */
@Composable
internal fun UnilateralReactiveHeaderRow(
  unitLabel: String,
  isCompleted: Boolean,
  isWarmup: Boolean,
  isTier0Uncalibrated: Boolean,
  isReactiveManual: Boolean,
  onSelectReactiveEffort: () -> Unit,
  onSelectReactiveManual: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = "L/R ${unitLabel.uppercase()}",
      style = typography.monoLabelSm.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
      color = colors.inkSecondary,
    )
    MetricEffortStatusBadge(
      isCompleted = isCompleted,
      isTier0Uncalibrated = isTier0Uncalibrated,
      isManual = isReactiveManual,
      onSelectEffort = onSelectReactiveEffort,
      onSelectManual = onSelectReactiveManual,
      tagPrefix = "entry_reactive",
      isWarmup = isWarmup,
      showNoBaselineWhenTier0 = false,
    )
  }
}

internal fun parseAnchorInputValue(
  raw: String,
  dimension: AnchorDimension,
  allowNegativeAnchor: Boolean,
  speedUnit: SpeedDisplayUnit,
): Double? {
  if (raw.isBlank()) return null
  val res = if (dimension == AnchorDimension.SPEED) {
    NumpadValidator.validateSpeed(raw, speedUnit)
  } else {
    NumpadValidator.validate(
      rawText = raw,
      mode = SetEntryValidator.anchorNumpadMode(dimension, speedUnit),
      allowNegativeLoad = allowNegativeAnchor,
      speedUnit = speedUnit,
    )
  }
  return (res as? NumpadValidationResult.Valid)?.value
}

internal fun formatAnchorValueForInput(
  value: Double,
  dimension: AnchorDimension,
  speedUnit: SpeedDisplayUnit,
): String = when (dimension) {
  AnchorDimension.SPEED -> NumpadValidator.speedInputFromMps(value, speedUnit)
  AnchorDimension.DURATION -> NumpadValidator.durationInputFromSeconds(value.roundToInt())
  else -> NumpadValidator.formatNumber(value)
}

internal fun formatReactiveValueForInput(value: Int, dimension: ReactiveDimension): String =
  if (dimension == ReactiveDimension.DURATION) {
    NumpadValidator.durationInputFromSeconds(value)
  } else {
    value.toString()
  }

internal fun computeMetricShortfall(
  state: SetEntryOverlayState.MetricEditor,
  effectivePlannedReactive: Int?,
  reactiveText: String,
  leftText: String,
  rightText: String,
): Boolean {
  if (state.isCompleted || state.isWarmup || state.isDropSet || effectivePlannedReactive == null) return false
  val entered = if (state.isUnilateralSplit) {
    val l = SetEntryValidator.parseReactiveValue(leftText, state.reactiveDimension)
    val r = SetEntryValidator.parseReactiveValue(rightText, state.reactiveDimension)
    if (l != null && r != null) minOf(l, r) else null
  } else {
    SetEntryValidator.parseReactiveValue(reactiveText, state.reactiveDimension)
  }
  return entered != null && entered < effectivePlannedReactive
}

internal fun buildEffortPreviewRequestEvent(
  state: SetEntryOverlayState.MetricEditor,
  requestId: Int,
  anchorText: String,
  reactiveText: String,
  leftText: String,
  rightText: String,
  speedUnit: SpeedDisplayUnit,
  anchorManual: Boolean,
  reactiveManual: Boolean,
  reactiveMinText: String = "",
  reactiveMaxText: String = "",
): SetEntryUiEvent.RequestEffortPreview? {
  val isTier0Uncalibrated = state.predictionTier == 0 && state.plannedAnchor == null
  if (state.isCompleted || state.isWarmup || isTier0Uncalibrated) return null
  val anchorVal = if (anchorManual) {
    parseAnchorInputValue(anchorText, state.anchorDimension, state.allowNegativeAnchor, speedUnit) ?: return null
  } else null
  val rDim = state.reactiveDimension
  val reactiveVal = if (reactiveManual && !state.isUnilateralSplit) SetEntryValidator.parseReactiveValue(reactiveText, rDim) else null
  val leftVal = if (reactiveManual && state.isUnilateralSplit) SetEntryValidator.parseReactiveValue(leftText, rDim) else null
  val rightVal = if (reactiveManual && state.isUnilateralSplit) SetEntryValidator.parseReactiveValue(rightText, rDim) else null
  val (rangeMin, rangeMax) = if (!reactiveManual && !state.isEffortLocked) {
    val minParsed = SetEntryValidator.parseReactiveValue(reactiveMinText, rDim)?.takeIf { it >= 1 }
    val maxParsed = SetEntryValidator.parseReactiveValue(reactiveMaxText, rDim)?.takeIf { it >= 1 }
    if (minParsed != null && maxParsed != null && maxParsed >= minParsed) minParsed to maxParsed else null to null
  } else {
    null to null
  }
  return SetEntryUiEvent.RequestEffortPreview(
    requestId = requestId,
    setId = state.setId,
    anchorValue = anchorVal,
    reactiveValue = reactiveVal,
    leftReactive = leftVal,
    rightReactive = rightVal,
    isAnchorManual = anchorManual,
    isReactiveManual = reactiveManual,
    targetReactiveMin = rangeMin,
    targetReactiveMax = rangeMax,
  )
}

internal fun resolveChainSyncFormatted(
  leftText: String,
  rightText: String,
  dimension: ReactiveDimension,
): String? {
  val lVal = SetEntryValidator.parseReactiveValue(leftText, dimension)
  val rVal = SetEntryValidator.parseReactiveValue(rightText, dimension)
  val syncVal = when {
    lVal != null && rVal != null -> maxOf(lVal, rVal)
    lVal != null -> lVal
    rVal != null -> rVal
    else -> null
  } ?: return null
  return formatReactiveValueForInput(syncVal, dimension)
}
