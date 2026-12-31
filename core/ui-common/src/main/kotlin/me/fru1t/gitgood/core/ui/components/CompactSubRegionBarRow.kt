package me.fru1t.gitgood.core.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Shared 1-line sub-region target-balance bar row (`ADR-020`) used by `:feature:branches`
 * and `:feature:today`.
 */
@Composable
fun CompactSubRegionBarRow(
  title: String,
  projectedShare: Float,
  targetShare: Float,
  scaleMax: Float,
  projectedPercentLabel: String,
  targetPercentLabel: String,
  isBonusOnly: Boolean,
  barColor: Color,
  valueColor: Color,
  rowTestTag: String,
  bonusTestTag: String,
  animationLabel: String,
  modifier: Modifier = Modifier,
  showTargetMarker: Boolean = !isBonusOnly,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val safeScale = scaleMax.coerceAtLeast(0.01f)
  val targetFraction = (targetShare / safeScale).coerceIn(0f, 1f)
  val actualFraction by animateFloatAsState(
    targetValue = (projectedShare / safeScale).coerceIn(0f, 1f),
    animationSpec = tween(durationMillis = 240),
    label = animationLabel,
  )

  Row(
    modifier = modifier
      .fillMaxWidth()
      .testTag(rowTestTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      text = title,
      style = typography.labelSm,
      color = colors.inkSecondary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.width(104.dp),
    )
    Box(
      modifier = Modifier
        .weight(1f)
        .testTag("${rowTestTag}_bar"),
    ) {
      HorizontalBalanceBarCanvas(
        actualFraction = actualFraction,
        targetFraction = targetFraction,
        barColor = barColor,
        showTargetMarker = showTargetMarker,
        barHeight = 7.dp,
      )
    }
    Row(
      modifier = Modifier.width(74.dp),
      horizontalArrangement = Arrangement.End,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (isBonusOnly) {
        Text(
          text = projectedPercentLabel,
          style = typography.monoMicro,
          color = valueColor,
          maxLines = 1,
          softWrap = false,
        )
        Spacer(modifier = Modifier.width(4.dp))
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.full),
          color = colors.xpSoftFill,
          border = BorderStroke(1.dp, colors.xpSoftBorder),
          modifier = Modifier.testTag(bonusTestTag),
        ) {
          Text(
            text = "Bonus",
            style = typography.monoMicro,
            color = colors.xpHi,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
          )
        }
      } else {
        Text(
          text = projectedPercentLabel,
          style = typography.monoMicro.copy(fontWeight = FontWeight.Bold),
          color = valueColor,
          maxLines = 1,
          softWrap = false,
        )
        Text(
          text = "/$targetPercentLabel",
          style = typography.monoMicro,
          color = colors.inkMuted,
          maxLines = 1,
          softWrap = false,
        )
      }
    }
  }
}

/**
 * Shared 1-line sub-region before->after delta-shift bar row used by `:feature:debrief`:
 * - Positive gain renders an extra radiant glow on the gained `[before..after]` segment.
 * - Negative loss renders a ghost/faded trail on the lost `[after..before]` segment.
 * - Includes a crisp vertical tick at the `before` share.
 */
@Composable
fun CompactSubRegionDeltaBarRow(
  title: String,
  beforePct: Int,
  afterPct: Int,
  deltaPct: Int,
  deltaLabel: String,
  hasAbsorbedXp: Boolean,
  accentColor: Color,
  rowTestTag: String,
  modifier: Modifier = Modifier,
  scaleMax: Float = 1f,
  animationLabel: String = "subregion_delta_$title",
  animationDelayMillis: Int = 0,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val safeScale = scaleMax.coerceAtLeast(0.01f)
  val beforeFraction = ((beforePct / 100f) / safeScale).coerceIn(0f, 1f)
  val livePct = if (hasAbsorbedXp) afterPct else beforePct
  val targetFraction = ((livePct / 100f) / safeScale).coerceIn(0f, 1f)
  val effectiveDelay = if (hasAbsorbedXp) animationDelayMillis.coerceAtLeast(0) else 0

  val animatedFraction by animateFloatAsState(
    targetValue = targetFraction,
    animationSpec = tween(
      durationMillis = if (hasAbsorbedXp) 220 else 0,
      delayMillis = effectiveDelay,
      easing = FastOutSlowInEasing,
    ),
    label = animationLabel,
  )
  val deltaAlpha by animateFloatAsState(
    targetValue = if (hasAbsorbedXp) 1f else 0f,
    animationSpec = tween(
      durationMillis = if (hasAbsorbedXp) 180 else 0,
      delayMillis = effectiveDelay,
    ),
    label = "${animationLabel}_alpha",
  )
  val displayPct = when {
    !hasAbsorbedXp -> beforePct
    afterPct == beforePct || animatedFraction == targetFraction -> afterPct
    else -> (animatedFraction * safeScale * 100f).roundToInt().coerceIn(
      minOf(beforePct, afterPct),
      maxOf(beforePct, afterPct),
    )
  }

  Row(
    modifier = modifier
      .fillMaxWidth()
      .testTag(rowTestTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      text = title,
      style = typography.labelSm,
      color = colors.inkSecondary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.width(104.dp),
    )
    Box(
      modifier = Modifier
        .weight(1f)
        .testTag("${rowTestTag}_bar"),
    ) {
      DeltaShiftBarCanvas(
        beforeFraction = beforeFraction,
        animatedFraction = animatedFraction,
        isGain = deltaPct > 0 || afterPct > beforePct,
        isLoss = deltaPct < 0 || afterPct < beforePct,
        accentColor = accentColor,
        barHeight = 7.dp,
      )
    }
    Row(
      modifier = Modifier.width(74.dp),
      horizontalArrangement = Arrangement.End,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "$displayPct%",
        style = typography.monoMicro.copy(fontWeight = FontWeight.Bold),
        color = if (deltaPct > 0 && hasAbsorbedXp && deltaAlpha > 0.05f) colors.inkPrimary else colors.inkSecondary,
        maxLines = 1,
        softWrap = false,
      )
      Spacer(modifier = Modifier.width(3.dp))
      Text(
        text = deltaLabel,
        style = typography.monoMicro.copy(fontWeight = FontWeight.Bold),
        color = when {
          deltaPct > 0 -> colors.commitHi
          deltaPct < 0 -> colors.inkMuted
          else -> colors.inkMuted.copy(alpha = 0.72f)
        },
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.graphicsLayer { alpha = deltaAlpha },
      )
    }
  }
}
