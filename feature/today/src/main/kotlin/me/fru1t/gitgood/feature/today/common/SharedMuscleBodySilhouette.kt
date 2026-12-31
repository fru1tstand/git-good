package me.fru1t.gitgood.feature.today.common

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle

/**
 * Shared Obsidian Forge male/female armored body or stick-figure Canvas silhouette colored per
 * muscle group via [ReadinessStyle.from], supporting multi-muscle highlighting (e.g. `ARMS` ->
 * `BICEPS + TRICEPS + FOREARMS`) and an optional pulsing Iron Man target reticle ping on
 * [reticleAnchor].
 */
@Composable
internal fun SharedMuscleBodySilhouette(
  muscles: Map<MajorMuscleGroup, MuscleNodeUi>,
  visualMode: PlayerVisualMode,
  selectedMuscles: Set<MajorMuscleGroup> = emptySet(),
  reticleAnchor: MajorMuscleGroup? = null,
  tagPrefix: String = "today_stick_figure_indicator",
  modifier: Modifier = Modifier,
  width: Dp = 104.dp,
  height: Dp = 186.dp,
) {
  fun styleFor(group: MajorMuscleGroup): ReadinessStyle {
    val node = muscles[group]
    return ReadinessStyle.from(
      readinessPct = node?.freshnessPct ?: 100f,
      isNeglected = node?.neglectState == NeglectState.NEGLECTED,
    )
  }

  val colors = GitGoodTheme.colors
  val styles = BodyZoneStyles(
    shoulders = styleFor(MajorMuscleGroup.SHOULDERS),
    chest = styleFor(MajorMuscleGroup.CHEST),
    back = styleFor(MajorMuscleGroup.BACK),
    core = styleFor(MajorMuscleGroup.CORE),
    arms = styleFor(
      if (MajorMuscleGroup.TRICEPS in selectedMuscles && MajorMuscleGroup.BICEPS !in selectedMuscles) {
        MajorMuscleGroup.TRICEPS
      } else {
        MajorMuscleGroup.BICEPS
      },
    ),
    forearms = styleFor(MajorMuscleGroup.FOREARMS),
    legs = styleFor(MajorMuscleGroup.LEGS),
  )
  val selectedStyle = reticleAnchor?.let(::styleFor)

  val pingState = if (reticleAnchor != null) {
    rememberInfiniteTransition(label = "hud_reticle_ping").animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 1900, easing = CubicBezierEasing(0f, 0f, 0.2f, 1f)),
        repeatMode = RepeatMode.Restart,
      ),
      label = "hud_reticle_ping_progress",
    )
  } else {
    null
  }

  Canvas(
    modifier = modifier
      .size(width = width, height = height)
      .semantics {
        contentDescription = when (visualMode) {
          PlayerVisualMode.MALE -> "Body Map: Male"
          PlayerVisualMode.FEMALE -> "Body Map: Female"
          PlayerVisualMode.STICK -> "Body Map: Stick Figure"
        }
      }
      .testTag(tagPrefix),
  ) {
    val w = size.width
    val h = size.height
    val cx = w / 2f

    when (visualMode) {
      PlayerVisualMode.MALE -> drawMaleArmoredBody(cx, w, h, colors, styles, selectedMuscles)
      PlayerVisualMode.FEMALE -> drawFemaleArmoredBody(cx, w, h, colors, styles, selectedMuscles)
      PlayerVisualMode.STICK -> drawStickFigure(cx, w, h, colors.inkSecondary, styles, selectedMuscles)
    }

    if (reticleAnchor != null && selectedStyle != null && pingState != null) {
      val pingProgress = pingState.value
      val anchor = reticleCenterFor(reticleAnchor, w, h)
      val pingRadius = (7f + pingProgress * 15f).dp.toPx()
      val pingAlpha = (1f - pingProgress).coerceIn(0f, 1f) * 0.85f
      drawCircle(selectedStyle.stroke.copy(alpha = pingAlpha), pingRadius, anchor, style = Stroke(1.6.dp.toPx()))
      drawCircle(colors.inkPrimary.copy(alpha = 0.9f), 3.dp.toPx(), anchor)
      drawCircle(selectedStyle.stroke, 6.dp.toPx(), anchor, style = Stroke(1.4.dp.toPx()))
    }
  }
}
