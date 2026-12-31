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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.ui.NumpadValidationResult
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.PaceUnit
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Per-metric Effort/Manual status badge with 1-tap Reset-to-Effort chip when manually overridden,
 * or muted `No baseline` pill on Tier-0 uncalibrated sets (`Q6` & `Q10`).
 */
@Composable
internal fun MetricEffortStatusBadge(
  isCompleted: Boolean,
  isTier0Uncalibrated: Boolean,
  isManual: Boolean,
  onResetToEffort: () -> Unit,
  tagPrefix: String,
  modifier: Modifier = Modifier,
) {
  if (isCompleted) return
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  when {
    isManual -> {
      Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.full),
          color = colors.xpSoftFill,
          border = BorderStroke(1.dp, colors.xpSoftBorder),
          modifier = Modifier.testTag("${tagPrefix}_manual_badge"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            GitGoodIcon(GitGoodIconType.EFFORT_MANUAL, contentDescription = null, tint = colors.xpHi, size = 11.dp)
            Text(
              text = "Manual",
              style = typography.monoMicro.copy(fontWeight = FontWeight.Bold),
              color = colors.xpHi,
              maxLines = 1,
            )
          }
        }
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
          Surface(
            onClick = onResetToEffort,
            shape = RoundedCornerShape(GitGoodRadii.full),
            color = colors.interactive,
            border = BorderStroke(1.dp, colors.borderStrong),
            modifier = Modifier.heightIn(min = 26.dp).testTag("${tagPrefix}_reset_effort"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              GitGoodIcon(GitGoodIconType.EFFORT_AUTO, contentDescription = null, tint = colors.inkPrimary, size = 11.dp)
              Text(
                text = "Reset",
                style = typography.monoMicro.copy(fontWeight = FontWeight.Bold),
                color = colors.inkPrimary,
                maxLines = 1,
              )
            }
          }
        }
      }
    }
    isTier0Uncalibrated -> {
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
    }
    else -> {
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.full),
        color = colors.interactive,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier.testTag("${tagPrefix}_effort_auto"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          GitGoodIcon(GitGoodIconType.EFFORT_AUTO, contentDescription = null, tint = colors.inkSecondary, size = 11.dp)
          Text(
            text = "Effort",
            style = typography.monoMicro.copy(fontWeight = FontWeight.SemiBold),
            color = colors.inkSecondary,
            maxLines = 1,
          )
        }
      }
    }
  }
}

/** Header row for the unilateral `L/R` reactive card matching the single-reactive card header. */
@Composable
internal fun UnilateralReactiveHeaderRow(
  unitLabel: String,
  isShortfall: Boolean,
  isCompleted: Boolean,
  isTier0Uncalibrated: Boolean,
  isReactiveManual: Boolean,
  onResetReactiveToEffort: () -> Unit,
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
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (isShortfall) AutoFailureShortfallBadge()
      MetricEffortStatusBadge(
        isCompleted = isCompleted,
        isTier0Uncalibrated = isTier0Uncalibrated,
        isManual = isReactiveManual,
        onResetToEffort = onResetReactiveToEffort,
        tagPrefix = "entry_reactive",
      )
    }
  }
}

internal fun parseAnchorInputValue(
  raw: String,
  dimension: AnchorDimension,
  allowNegativeAnchor: Boolean,
  paceUnit: PaceUnit,
): Double? {
  if (raw.isBlank()) return null
  return (NumpadValidator.validate(
    rawText = raw,
    mode = SetEntryValidator.anchorNumpadMode(dimension),
    allowNegativeLoad = allowNegativeAnchor,
    paceUnit = paceUnit,
  ) as? NumpadValidationResult.Valid)?.value
}

internal fun formatAnchorValueForInput(
  value: Double,
  dimension: AnchorDimension,
  paceUnit: PaceUnit,
): String = when (dimension) {
  AnchorDimension.SPEED -> NumpadValidator.paceInputFromSpeedMps(value, paceUnit)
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
  paceUnit: PaceUnit,
  anchorManual: Boolean,
  reactiveManual: Boolean,
): SetEntryUiEvent.RequestEffortPreview? {
  val isTier0Uncalibrated = state.predictionTier == 0 && state.plannedAnchor == null
  if (state.isCompleted || state.isWarmup || isTier0Uncalibrated) return null
  val anchorVal = if (anchorManual) {
    parseAnchorInputValue(anchorText, state.anchorDimension, state.allowNegativeAnchor, paceUnit) ?: return null
  } else null
  val rDim = state.reactiveDimension
  val reactiveVal = if (reactiveManual && !state.isUnilateralSplit) SetEntryValidator.parseReactiveValue(reactiveText, rDim) else null
  val leftVal = if (reactiveManual && state.isUnilateralSplit) SetEntryValidator.parseReactiveValue(leftText, rDim) else null
  val rightVal = if (reactiveManual && state.isUnilateralSplit) SetEntryValidator.parseReactiveValue(rightText, rDim) else null
  return SetEntryUiEvent.RequestEffortPreview(
    requestId = requestId,
    setId = state.setId,
    anchorValue = anchorVal,
    reactiveValue = reactiveVal,
    leftReactive = leftVal,
    rightReactive = rightVal,
    isAnchorManual = anchorManual,
    isReactiveManual = reactiveManual,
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
