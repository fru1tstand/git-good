package me.fru1t.gitgood.feature.today.hub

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
 * Obsidian Forge body / stick-figure Canvas silhouette colored per muscle group via
 * [ReadinessStyle.from], with a pulsing Iron Man target reticle ping on [reticleAnchor].
 */
@Composable
internal fun TodayHubBodySilhouette(
  muscles: Map<MajorMuscleGroup, MuscleNodeUi>,
  stickFigureMode: Boolean,
  selectedMuscles: Set<MajorMuscleGroup> = emptySet(),
  reticleAnchor: MajorMuscleGroup? = null,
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
  val chestStyle = styleFor(MajorMuscleGroup.CHEST)
  val shouldersStyle = styleFor(MajorMuscleGroup.SHOULDERS)
  val backStyle = styleFor(MajorMuscleGroup.BACK)
  val coreStyle = styleFor(MajorMuscleGroup.CORE)
  val legsStyle = styleFor(MajorMuscleGroup.LEGS)
  val armsStyle = styleFor(
    if (MajorMuscleGroup.TRICEPS in selectedMuscles && MajorMuscleGroup.BICEPS !in selectedMuscles) {
      MajorMuscleGroup.TRICEPS
    } else {
      MajorMuscleGroup.BICEPS
    },
  )
  val forearmsStyle = styleFor(MajorMuscleGroup.FOREARMS)
  val selectedStyle = reticleAnchor?.let(::styleFor)

  val pingTransition = rememberInfiniteTransition(label = "hud_reticle_ping")
  val pingProgressState = pingTransition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1900, easing = CubicBezierEasing(0f, 0f, 0.2f, 1f)),
      repeatMode = RepeatMode.Restart,
    ),
    label = "hud_reticle_ping_progress",
  )

  Canvas(
    modifier = modifier
      .size(width = width, height = height)
      .semantics {
        contentDescription = if (stickFigureMode) {
          "Body Map: Stick Figure Mode"
        } else {
          "Body Map & 9-Muscle Nonagon"
        }
      }
      .testTag("today_stick_figure_indicator"),
  ) {
    val w = size.width
    val h = size.height
    val cx = w / 2f

    if (stickFigureMode) {
      drawStickFigure(
        cx = cx,
        w = w,
        h = h,
        headStroke = colors.inkSecondary,
        shoulders = shouldersStyle.stroke,
        chest = chestStyle.stroke,
        core = coreStyle.stroke,
        arms = armsStyle.stroke,
        forearms = forearmsStyle.stroke,
        legs = legsStyle.stroke,
      )
    } else {
      drawArmoredBody(
        cx = cx,
        w = w,
        h = h,
        colors = colors,
        shoulders = shouldersStyle,
        chest = chestStyle,
        back = backStyle,
        core = coreStyle,
        arms = armsStyle,
        forearms = forearmsStyle,
        legs = legsStyle,
        selectedMuscles = selectedMuscles,
      )
    }

    if (reticleAnchor != null && selectedStyle != null) {
      val pingProgress = pingProgressState.value
      val anchor = reticleCenterFor(reticleAnchor, w, h)
      val pingRadius = (7f + pingProgress * 15f).dp.toPx()
      val pingAlpha = (1f - pingProgress).coerceIn(0f, 1f) * 0.85f
      drawCircle(
        color = selectedStyle.stroke.copy(alpha = pingAlpha),
        radius = pingRadius,
        center = anchor,
        style = Stroke(width = 1.6.dp.toPx()),
      )
      drawCircle(
        color = colors.inkPrimary.copy(alpha = 0.9f),
        radius = 3.dp.toPx(),
        center = anchor,
      )
      drawCircle(
        color = selectedStyle.stroke,
        radius = 6.dp.toPx(),
        center = anchor,
        style = Stroke(width = 1.4.dp.toPx()),
      )
    }
  }
}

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
  shoulders: Color,
  chest: Color,
  core: Color,
  arms: Color,
  forearms: Color,
  legs: Color,
) {
  val strokeW = 3.2.dp.toPx()
  drawCircle(
    color = headStroke,
    radius = w * 0.12f,
    center = Offset(cx, h * 0.11f),
    style = Stroke(width = 2.dp.toPx()),
  )
  drawLine(chest, Offset(cx, h * 0.17f), Offset(cx, h * 0.36f), strokeW, cap = StrokeCap.Round)
  drawLine(core, Offset(cx, h * 0.36f), Offset(cx, h * 0.56f), strokeW, cap = StrokeCap.Round)
  drawLine(shoulders, Offset(w * 0.22f, h * 0.24f), Offset(w * 0.78f, h * 0.24f), strokeW, cap = StrokeCap.Round)
  drawLine(arms, Offset(w * 0.22f, h * 0.24f), Offset(w * 0.14f, h * 0.40f), strokeW, cap = StrokeCap.Round)
  drawLine(arms, Offset(w * 0.78f, h * 0.24f), Offset(w * 0.86f, h * 0.40f), strokeW, cap = StrokeCap.Round)
  drawLine(forearms, Offset(w * 0.14f, h * 0.40f), Offset(w * 0.11f, h * 0.55f), strokeW * 0.85f, cap = StrokeCap.Round)
  drawLine(forearms, Offset(w * 0.86f, h * 0.40f), Offset(w * 0.89f, h * 0.55f), strokeW * 0.85f, cap = StrokeCap.Round)
  drawLine(legs, Offset(cx, h * 0.56f), Offset(w * 0.33f, h * 0.90f), strokeW * 1.05f, cap = StrokeCap.Round)
  drawLine(legs, Offset(cx, h * 0.56f), Offset(w * 0.67f, h * 0.90f), strokeW * 1.05f, cap = StrokeCap.Round)
}

private fun DrawScope.drawArmoredBody(
  cx: Float,
  w: Float,
  h: Float,
  colors: GitGoodColors,
  shoulders: ReadinessStyle,
  chest: ReadinessStyle,
  back: ReadinessStyle,
  core: ReadinessStyle,
  arms: ReadinessStyle,
  forearms: ReadinessStyle,
  legs: ReadinessStyle,
  selectedMuscles: Set<MajorMuscleGroup>,
) {
  fun zoneStroke(vararg groups: MajorMuscleGroup) = Stroke(
    width = if (groups.any { it in selectedMuscles }) 2.4.dp.toPx() else 1.2.dp.toPx(),
  )

  fun zoneAlpha(vararg groups: MajorMuscleGroup): Float =
    if (selectedMuscles.isEmpty() || groups.any { it in selectedMuscles }) 1f else 0.42f

  drawCircle(color = colors.elevated, radius = w * 0.12f, center = Offset(cx, h * 0.10f))
  drawCircle(
    color = colors.borderStrong,
    radius = w * 0.12f,
    center = Offset(cx, h * 0.10f),
    style = Stroke(width = 1.4.dp.toPx()),
  )

  val backAlpha = zoneAlpha(MajorMuscleGroup.BACK)
  drawRoundRect(
    color = back.fill.copy(alpha = back.fill.alpha * backAlpha),
    topLeft = Offset(w * 0.25f, h * 0.21f),
    size = Size(w * 0.50f, h * 0.18f),
    cornerRadius = CornerRadius(10.dp.toPx()),
  )
  drawRoundRect(
    color = back.stroke.copy(alpha = 0.65f * backAlpha),
    topLeft = Offset(w * 0.25f, h * 0.21f),
    size = Size(w * 0.50f, h * 0.18f),
    cornerRadius = CornerRadius(10.dp.toPx()),
    style = zoneStroke(MajorMuscleGroup.BACK),
  )

  val deltR = w * 0.105f
  val deltAlpha = zoneAlpha(MajorMuscleGroup.SHOULDERS)
  listOf(Offset(w * 0.22f, h * 0.24f), Offset(w * 0.78f, h * 0.24f)).forEach { pt ->
    drawCircle(shoulders.fill.copy(alpha = shoulders.fill.alpha * deltAlpha), radius = deltR, center = pt)
    drawCircle(shoulders.stroke.copy(alpha = deltAlpha), radius = deltR, center = pt, style = zoneStroke(MajorMuscleGroup.SHOULDERS))
  }

  val chestAlpha = zoneAlpha(MajorMuscleGroup.CHEST, MajorMuscleGroup.CARDIO)
  drawRoundRect(
    color = chest.fill.copy(alpha = chest.fill.alpha * chestAlpha),
    topLeft = Offset(w * 0.30f, h * 0.22f),
    size = Size(w * 0.40f, h * 0.13f),
    cornerRadius = CornerRadius(6.dp.toPx()),
  )
  drawRoundRect(
    color = chest.stroke.copy(alpha = chestAlpha),
    topLeft = Offset(w * 0.30f, h * 0.22f),
    size = Size(w * 0.40f, h * 0.13f),
    cornerRadius = CornerRadius(6.dp.toPx()),
    style = zoneStroke(MajorMuscleGroup.CHEST, MajorMuscleGroup.CARDIO),
  )

  val coreAlpha = zoneAlpha(MajorMuscleGroup.CORE)
  drawRoundRect(
    color = core.fill.copy(alpha = core.fill.alpha * coreAlpha),
    topLeft = Offset(w * 0.34f, h * 0.37f),
    size = Size(w * 0.32f, h * 0.18f),
    cornerRadius = CornerRadius(6.dp.toPx()),
  )
  drawRoundRect(
    color = core.stroke.copy(alpha = coreAlpha),
    topLeft = Offset(w * 0.34f, h * 0.37f),
    size = Size(w * 0.32f, h * 0.18f),
    cornerRadius = CornerRadius(6.dp.toPx()),
    style = zoneStroke(MajorMuscleGroup.CORE),
  )

  val armAlpha = zoneAlpha(MajorMuscleGroup.BICEPS, MajorMuscleGroup.TRICEPS)
  val armStroke = zoneStroke(MajorMuscleGroup.BICEPS, MajorMuscleGroup.TRICEPS)
  val forearmAlpha = zoneAlpha(MajorMuscleGroup.FOREARMS)
  listOf(w * 0.12f, w * 0.77f).forEach { x ->
    drawRoundRect(arms.fill.copy(alpha = arms.fill.alpha * armAlpha), Offset(x, h * 0.30f), Size(w * 0.11f, h * 0.14f), CornerRadius(5.dp.toPx()))
    drawRoundRect(arms.stroke.copy(alpha = armAlpha), Offset(x, h * 0.30f), Size(w * 0.11f, h * 0.14f), CornerRadius(5.dp.toPx()), style = armStroke)
    drawRoundRect(forearms.fill.copy(alpha = forearms.fill.alpha * forearmAlpha), Offset(x + 1f, h * 0.45f), Size(w * 0.095f, h * 0.13f), CornerRadius(4.dp.toPx()))
    drawRoundRect(forearms.stroke.copy(alpha = forearmAlpha), Offset(x + 1f, h * 0.45f), Size(w * 0.095f, h * 0.13f), CornerRadius(4.dp.toPx()), style = zoneStroke(MajorMuscleGroup.FOREARMS))
  }

  val legsAlpha = zoneAlpha(MajorMuscleGroup.LEGS)
  listOf(w * 0.30f, w * 0.53f).forEach { x ->
    drawRoundRect(legs.fill.copy(alpha = legs.fill.alpha * legsAlpha), Offset(x, h * 0.57f), Size(w * 0.17f, h * 0.34f), CornerRadius(7.dp.toPx()))
    drawRoundRect(legs.stroke.copy(alpha = legsAlpha), Offset(x, h * 0.57f), Size(w * 0.17f, h * 0.34f), CornerRadius(7.dp.toPx()), style = zoneStroke(MajorMuscleGroup.LEGS))
  }
}
