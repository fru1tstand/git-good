package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun BalanceBarRowLayout(
  title: String,
  titleStyle: TextStyle,
  titleColor: Color,
  projectedShare: Float,
  targetShare: Float,
  scaleMax: Float,
  projectedPercentLabel: String,
  targetPercentLabel: String,
  targetLabelColor: Color,
  barColor: Color,
  valueColor: Color,
  barHeight: Dp,
  showTargetMarker: Boolean,
  rowTestTag: String,
  animationLabel: String,
  badge: (@Composable () -> Unit)? = null,
) {
  val typography = GitGoodTheme.typography
  val targetFraction = (targetShare / scaleMax).coerceIn(0f, 1f)
  val actualFraction by animateFloatAsState(
    targetValue = (projectedShare / scaleMax).coerceIn(0f, 1f),
    animationSpec = tween(durationMillis = 240),
    label = animationLabel,
  )

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag(rowTestTag),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(text = title, style = titleStyle, color = titleColor)
      badge?.invoke()
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.Bottom,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        if (showTargetMarker) {
          TargetMarkerLabel(
            targetFraction = targetFraction,
            label = targetPercentLabel,
            color = targetLabelColor,
          )
        }
        HorizontalBalanceBarCanvas(
          actualFraction = actualFraction,
          targetFraction = targetFraction,
          barColor = barColor,
          showTargetMarker = showTargetMarker,
          barHeight = barHeight,
        )
      }
      Text(
        text = projectedPercentLabel,
        style = typography.monoLabelSm,
        color = valueColor,
        textAlign = TextAlign.End,
        modifier = Modifier.width(40.dp),
      )
    }
  }
}

@Composable
internal fun CompactSubRegionBarRow(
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
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val targetFraction = (targetShare / scaleMax).coerceIn(0f, 1f)
  val actualFraction by animateFloatAsState(
    targetValue = (projectedShare / scaleMax).coerceIn(0f, 1f),
    animationSpec = tween(durationMillis = 240),
    label = animationLabel,
  )

  Row(
    modifier = Modifier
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
        showTargetMarker = !isBonusOnly,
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

@Composable
private fun TargetMarkerLabel(
  targetFraction: Float,
  label: String,
  color: Color,
  modifier: Modifier = Modifier,
) {
  val typography = GitGoodTheme.typography
  Layout(
    modifier = modifier.fillMaxWidth(),
    content = {
      Text(text = label, style = typography.monoMicro, color = color, maxLines = 1)
    },
  ) { measurables, constraints ->
    val placeable = measurables.first().measure(constraints.copy(minWidth = 0))
    val trackWidth = constraints.maxWidth
    val targetX = (trackWidth * targetFraction.coerceIn(0f, 1f)).roundToInt()
    val clampedX = (targetX - placeable.width / 2)
      .coerceIn(0, (trackWidth - placeable.width).coerceAtLeast(0))
    layout(trackWidth, placeable.height) {
      placeable.placeRelative(x = clampedX, y = 0)
    }
  }
}

@Composable
private fun HorizontalBalanceBarCanvas(
  actualFraction: Float,
  targetFraction: Float,
  barColor: Color,
  showTargetMarker: Boolean,
  barHeight: Dp,
) {
  val colors = GitGoodTheme.colors
  val canvasHeight = barHeight + 2.dp
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(canvasHeight),
  ) {
    Canvas(modifier = Modifier.matchParentSize()) {
      val barTop = 1.dp.toPx()
      val trackH = barHeight.toPx().coerceAtLeast(1f)
      val radius = CornerRadius(trackH / 2f, trackH / 2f)
      drawRoundRect(
        color = colors.canvas,
        topLeft = Offset(0f, barTop),
        size = Size(size.width, trackH),
        cornerRadius = radius,
      )
      drawRoundRect(
        color = colors.border,
        topLeft = Offset(0f, barTop),
        size = Size(size.width, trackH),
        cornerRadius = radius,
        style = Stroke(width = 1.dp.toPx()),
      )
      val fillW = (size.width * actualFraction.coerceIn(0f, 1f))
      if (fillW > 0.5f && barColor.alpha > 0f) {
        drawRoundRect(
          color = barColor,
          topLeft = Offset(0f, barTop),
          size = Size(fillW, trackH),
          cornerRadius = radius,
        )
      }
      if (showTargetMarker) {
        val markerX = (size.width * targetFraction.coerceIn(0f, 1f))
          .coerceIn(1.dp.toPx(), (size.width - 1.dp.toPx()).coerceAtLeast(1.dp.toPx()))
        drawLine(
          color = colors.inkPrimary.copy(alpha = 0.85f),
          start = Offset(markerX, 0f),
          end = Offset(markerX, size.height),
          strokeWidth = 2.dp.toPx(),
          cap = StrokeCap.Round,
        )
      }
    }
  }
}
