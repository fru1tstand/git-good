package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.ui.components.HorizontalBalanceBarCanvas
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
