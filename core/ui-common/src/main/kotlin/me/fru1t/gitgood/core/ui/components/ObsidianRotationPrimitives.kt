package me.fru1t.gitgood.core.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Pulsing commit-green dot + `ACTIVE ROTATION` label shared across Today Hub, Picker, and Library. */
@Composable
fun PulsingActiveRotationLabel(
  dotTestTag: String = "active_rotation_dot",
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val transition = rememberInfiniteTransition(label = "active_rotation_pulse")
  val dotAlpha by transition.animateFloat(
    initialValue = 1f,
    targetValue = 0.35f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "active_rotation_dot_alpha",
  )

  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .size(6.dp)
        .graphicsLayer { alpha = dotAlpha }
        .background(color = colors.commit, shape = CircleShape)
        .testTag(dotTestTag),
    )
    Text(
      text = "ACTIVE ROTATION",
      style = GitGoodTheme.typography.monoLabelSm,
      color = colors.commitHi,
    )
  }
}

/** Dashed-border empty state card shown when no training rotation is currently active. */
@Composable
fun NoActiveRotationCard(
  hasAnyRotations: Boolean,
  cardTestTag: String = "no_rotations_card",
  bodyTestTag: String = "no_rotations_body",
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val shape = RoundedCornerShape(GitGoodRadii.lg)
  val title = if (hasAnyRotations) "No Active Rotation" else "No Rotations Yet"
  val body = if (hasAnyRotations) {
    "Activate a rotation below or create a new one."
  } else {
    "Rotations let you plan a series of workouts. Bonus XP is rewarded for completing balanced rotations!"
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(shape)
      .background(colors.card)
      .drawBehind {
        val strokePx = 1.4.dp.toPx()
        val inset = strokePx / 2f
        val radius = GitGoodRadii.lg.toPx()
        drawRoundRect(
          color = colors.borderStrong,
          topLeft = Offset(inset, inset),
          size = Size(size.width - strokePx, size.height - strokePx),
          cornerRadius = CornerRadius(radius, radius),
          style = Stroke(
            width = strokePx,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
          ),
        )
      }
      .padding(horizontal = 12.dp, vertical = 14.dp)
      .testTag(cardTestTag),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(text = title, style = typography.titleMd, color = colors.inkPrimary)
    Text(
      text = body,
      style = typography.bodyMd,
      color = colors.inkSecondary,
      modifier = Modifier.testTag(bodyTestTag),
    )
  }
}
