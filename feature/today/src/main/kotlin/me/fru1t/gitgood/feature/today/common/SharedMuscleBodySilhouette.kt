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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.ui.theme.GitGoodColors
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle

/**
 * Shared Obsidian Forge body / stick-figure Canvas silhouette colored per muscle group via
 * [ReadinessStyle.from], supporting multi-muscle highlighting (e.g. `ARMS` -> `BICEPS + TRICEPS +
 * FOREARMS`) and an optional pulsing Iron Man target reticle ping on [reticleAnchor].
 */
@Composable
internal fun SharedMuscleBodySilhouette(
  muscles: Map<MajorMuscleGroup, MuscleNodeUi>,
  stickFigureMode: Boolean,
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
        contentDescription = if (stickFigureMode) "Body Map: Stick Figure Mode" else "Body Map & 9-Muscle Nonagon"
      }
      .testTag(tagPrefix),
  ) {
    val w = size.width
    val h = size.height
    val cx = w / 2f

    if (stickFigureMode) {
      drawStickFigure(cx, w, h, colors.inkSecondary, styles, selectedMuscles)
    } else {
      drawArmoredBody(cx, w, h, colors, styles, selectedMuscles)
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

private class BodyZoneStyles(
  val shoulders: ReadinessStyle,
  val chest: ReadinessStyle,
  val back: ReadinessStyle,
  val core: ReadinessStyle,
  val arms: ReadinessStyle,
  val forearms: ReadinessStyle,
  val legs: ReadinessStyle,
)

private fun reticleCenterFor(muscle: MajorMuscleGroup, w: Float, h: Float): Offset = when (muscle) {
  MajorMuscleGroup.CHEST -> Offset(w * 0.50f, h * 0.28f)
  MajorMuscleGroup.SHOULDERS -> Offset(w * 0.24f, h * 0.24f)
  MajorMuscleGroup.BACK -> Offset(w * 0.62f, h * 0.30f)
  MajorMuscleGroup.BICEPS -> Offset(w * 0.82f, h * 0.37f)
  MajorMuscleGroup.TRICEPS -> Offset(w * 0.18f, h * 0.37f)
  MajorMuscleGroup.FOREARMS -> Offset(w * 0.82f, h * 0.51f)
  MajorMuscleGroup.CORE -> Offset(w * 0.50f, h * 0.46f)
  MajorMuscleGroup.LEGS -> Offset(w * 0.39f, h * 0.72f)
  MajorMuscleGroup.CARDIO -> Offset(w * 0.50f, h * 0.28f)
}

private fun DrawScope.drawStickFigure(
  cx: Float,
  w: Float,
  h: Float,
  headStroke: Color,
  s: BodyZoneStyles,
  selectedMuscles: Set<MajorMuscleGroup>,
) {
  fun alphaFor(vararg groups: MajorMuscleGroup) =
    if (selectedMuscles.isEmpty() || groups.any { it in selectedMuscles }) 1f else 0.42f

  fun widthFor(base: Float, vararg groups: MajorMuscleGroup) =
    if (groups.any { it in selectedMuscles }) base * 1.35f else base

  val baseW = 3.2.dp.toPx()
  drawCircle(headStroke, w * 0.12f, Offset(cx, h * 0.11f), style = Stroke(2.dp.toPx()))
  drawLine(s.chest.stroke.copy(alpha = alphaFor(MajorMuscleGroup.CHEST)), Offset(cx, h * 0.17f), Offset(cx, h * 0.36f), widthFor(baseW, MajorMuscleGroup.CHEST), StrokeCap.Round)
  drawLine(s.core.stroke.copy(alpha = alphaFor(MajorMuscleGroup.CORE)), Offset(cx, h * 0.36f), Offset(cx, h * 0.56f), widthFor(baseW, MajorMuscleGroup.CORE), StrokeCap.Round)
  drawLine(s.shoulders.stroke.copy(alpha = alphaFor(MajorMuscleGroup.SHOULDERS)), Offset(w * 0.22f, h * 0.24f), Offset(w * 0.78f, h * 0.24f), widthFor(baseW, MajorMuscleGroup.SHOULDERS), StrokeCap.Round)
  val armAlpha = alphaFor(MajorMuscleGroup.BICEPS, MajorMuscleGroup.TRICEPS)
  val armW = widthFor(baseW, MajorMuscleGroup.BICEPS, MajorMuscleGroup.TRICEPS)
  drawLine(s.arms.stroke.copy(alpha = armAlpha), Offset(w * 0.22f, h * 0.24f), Offset(w * 0.14f, h * 0.40f), armW, StrokeCap.Round)
  drawLine(s.arms.stroke.copy(alpha = armAlpha), Offset(w * 0.78f, h * 0.24f), Offset(w * 0.86f, h * 0.40f), armW, StrokeCap.Round)
  val foreAlpha = alphaFor(MajorMuscleGroup.FOREARMS)
  val foreW = widthFor(baseW * 0.85f, MajorMuscleGroup.FOREARMS)
  drawLine(s.forearms.stroke.copy(alpha = foreAlpha), Offset(w * 0.14f, h * 0.40f), Offset(w * 0.11f, h * 0.55f), foreW, StrokeCap.Round)
  drawLine(s.forearms.stroke.copy(alpha = foreAlpha), Offset(w * 0.86f, h * 0.40f), Offset(w * 0.89f, h * 0.55f), foreW, StrokeCap.Round)
  val legAlpha = alphaFor(MajorMuscleGroup.LEGS)
  val legW = widthFor(baseW * 1.05f, MajorMuscleGroup.LEGS)
  drawLine(s.legs.stroke.copy(alpha = legAlpha), Offset(cx, h * 0.56f), Offset(w * 0.33f, h * 0.90f), legW, StrokeCap.Round)
  drawLine(s.legs.stroke.copy(alpha = legAlpha), Offset(cx, h * 0.56f), Offset(w * 0.67f, h * 0.90f), legW, StrokeCap.Round)
}

private fun DrawScope.drawArmoredBody(
  cx: Float,
  w: Float,
  h: Float,
  colors: GitGoodColors,
  s: BodyZoneStyles,
  selectedMuscles: Set<MajorMuscleGroup>,
) {
  fun drawZoneBox(
    style: ReadinessStyle,
    topLeft: Offset,
    size: Size,
    corner: Dp,
    strokeScale: Float = 1f,
    vararg groups: MajorMuscleGroup,
  ) {
    val alpha = if (selectedMuscles.isEmpty() || groups.any { it in selectedMuscles }) 1f else 0.42f
    val stroke = Stroke(width = if (groups.any { it in selectedMuscles }) 2.4.dp.toPx() else 1.2.dp.toPx())
    val cr = CornerRadius(corner.toPx())
    drawRoundRect(style.fill.copy(alpha = style.fill.alpha * alpha), topLeft, size, cr)
    drawRoundRect(style.stroke.copy(alpha = strokeScale * alpha), topLeft, size, cr, style = stroke)
  }

  drawCircle(colors.elevated, w * 0.12f, Offset(cx, h * 0.10f))
  drawCircle(colors.borderStrong, w * 0.12f, Offset(cx, h * 0.10f), style = Stroke(1.4.dp.toPx()))

  drawZoneBox(s.back, Offset(w * 0.25f, h * 0.21f), Size(w * 0.50f, h * 0.18f), 10.dp, 0.65f, MajorMuscleGroup.BACK)

  val deltAlpha = if (selectedMuscles.isEmpty() || MajorMuscleGroup.SHOULDERS in selectedMuscles) 1f else 0.42f
  val deltStroke = Stroke(width = if (MajorMuscleGroup.SHOULDERS in selectedMuscles) 2.4.dp.toPx() else 1.2.dp.toPx())
  listOf(Offset(w * 0.22f, h * 0.24f), Offset(w * 0.78f, h * 0.24f)).forEach { pt ->
    drawCircle(s.shoulders.fill.copy(alpha = s.shoulders.fill.alpha * deltAlpha), w * 0.105f, pt)
    drawCircle(s.shoulders.stroke.copy(alpha = deltAlpha), w * 0.105f, pt, style = deltStroke)
  }

  drawZoneBox(s.chest, Offset(w * 0.30f, h * 0.22f), Size(w * 0.40f, h * 0.13f), 6.dp, 1f, MajorMuscleGroup.CHEST, MajorMuscleGroup.CARDIO)
  drawZoneBox(s.core, Offset(w * 0.34f, h * 0.37f), Size(w * 0.32f, h * 0.18f), 6.dp, 1f, MajorMuscleGroup.CORE)

  listOf(w * 0.12f, w * 0.77f).forEach { x ->
    drawZoneBox(s.arms, Offset(x, h * 0.30f), Size(w * 0.11f, h * 0.14f), 5.dp, 1f, MajorMuscleGroup.BICEPS, MajorMuscleGroup.TRICEPS)
    drawZoneBox(s.forearms, Offset(x + 1f, h * 0.45f), Size(w * 0.095f, h * 0.13f), 4.dp, 1f, MajorMuscleGroup.FOREARMS)
  }
  listOf(w * 0.30f, w * 0.53f).forEach { x ->
    drawZoneBox(s.legs, Offset(x, h * 0.57f), Size(w * 0.17f, h * 0.34f), 7.dp, 1f, MajorMuscleGroup.LEGS)
  }
}
