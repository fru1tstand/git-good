package me.fru1t.gitgood.feature.today.picker

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

internal val PickerPopEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

internal val VIBES_ROTATING_PROMPTS: List<String> = listOf(
  "I want to work on my back",
  "leg day",
  "quick workout",
  "prep for a pickleball tournament",
  "work on my muscle imbalance",
)

internal fun pickerLootPopInTransition(density: Density): ContentTransform {
  val enterOffsetPx = with(density) { 10.dp.roundToPx() }
  val enter = fadeIn(animationSpec = tween(durationMillis = 350, easing = PickerPopEase)) +
    scaleIn(
      initialScale = 0.95f,
      animationSpec = tween(durationMillis = 350, easing = PickerPopEase),
    ) +
    slideInVertically(
      initialOffsetY = { enterOffsetPx },
      animationSpec = tween(durationMillis = 350, easing = PickerPopEase),
    )
  val exit = fadeOut(animationSpec = tween(durationMillis = 120))
  return enter togetherWith exit
}

internal fun vibesPromptSlideTransition(density: Density): ContentTransform {
  val offsetPx = with(density) { 6.dp.roundToPx() }
  val enter = fadeIn(animationSpec = tween(durationMillis = 280, easing = PickerPopEase)) +
    slideInVertically(
      initialOffsetY = { offsetPx },
      animationSpec = tween(durationMillis = 280, easing = PickerPopEase),
    )
  val exit = fadeOut(animationSpec = tween(durationMillis = 180)) +
    slideOutVertically(
      targetOffsetY = { -offsetPx },
      animationSpec = tween(durationMillis = 180),
    )
  return enter togetherWith exit
}

@Composable
internal fun Modifier.cardSlamEntrance(
  delayMillis: Int = 0,
): Modifier {
  val progress = remember { Animatable(0f) }
  LaunchedEffect(delayMillis) {
    progress.animateTo(
      targetValue = 1f,
      animationSpec = tween(
        durationMillis = 420,
        delayMillis = delayMillis,
        easing = LinearEasing,
      ),
    )
  }
  return this.graphicsLayer {
    val p = progress.value
    alpha = (p / 0.62f).coerceIn(0f, 1f)
    val scale = when {
      p < 0.62f -> lerpFloat(1.18f, 0.96f, p / 0.62f)
      p < 0.82f -> lerpFloat(0.96f, 1.015f, (p - 0.62f) / 0.20f)
      else -> lerpFloat(1.015f, 1f, (p - 0.82f) / 0.18f)
    }
    scaleX = scale
    scaleY = scale
    translationY = when {
      p < 0.62f -> lerpFloat(26.dp.toPx(), 2.dp.toPx(), p / 0.62f)
      p < 0.82f -> lerpFloat(2.dp.toPx(), (-2).dp.toPx(), (p - 0.62f) / 0.20f)
      else -> lerpFloat((-2).dp.toPx(), 0f, (p - 0.82f) / 0.18f)
    }
    rotationX = when {
      p < 0.62f -> lerpFloat(10f, -2f, p / 0.62f)
      else -> lerpFloat(-2f, 0f, (p - 0.62f) / 0.38f)
    }
    cameraDistance = 12f * density
  }
}

private fun lerpFloat(start: Float, end: Float, fraction: Float): Float {
  val t = fraction.coerceIn(0f, 1f)
  return start + (end - start) * t
}
