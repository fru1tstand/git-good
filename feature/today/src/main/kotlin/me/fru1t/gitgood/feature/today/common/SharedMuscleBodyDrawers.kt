package me.fru1t.gitgood.feature.today.common

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.theme.GitGoodColors
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle

internal class BodyZoneStyles(
  val shoulders: ReadinessStyle,
  val chest: ReadinessStyle,
  val back: ReadinessStyle,
  val core: ReadinessStyle,
  val arms: ReadinessStyle,
  val forearms: ReadinessStyle,
  val legs: ReadinessStyle,
)

internal fun reticleCenterFor(muscle: MajorMuscleGroup, w: Float, h: Float): Offset = when (muscle) {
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

internal fun DrawScope.drawStickFigure(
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

internal fun DrawScope.drawMaleArmoredBody(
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

internal fun DrawScope.drawFemaleArmoredBody(
  cx: Float,
  w: Float,
  h: Float,
  colors: GitGoodColors,
  s: BodyZoneStyles,
  selectedMuscles: Set<MajorMuscleGroup>,
) {
  fun drawZonePath(
    style: ReadinessStyle,
    path: Path,
    strokeScale: Float = 1f,
    vararg groups: MajorMuscleGroup,
  ) {
    val alpha = if (selectedMuscles.isEmpty() || groups.any { it in selectedMuscles }) 1f else 0.42f
    val stroke = Stroke(width = if (groups.any { it in selectedMuscles }) 2.4.dp.toPx() else 1.2.dp.toPx())
    drawPath(path, color = style.fill.copy(alpha = style.fill.alpha * alpha))
    drawPath(path, color = style.stroke.copy(alpha = strokeScale * alpha), style = stroke)
  }

  fun drawZoneBox(
    style: ReadinessStyle,
    topLeft: Offset,
    size: Size,
    corner: Dp,
    vararg groups: MajorMuscleGroup,
  ) {
    val alpha = if (selectedMuscles.isEmpty() || groups.any { it in selectedMuscles }) 1f else 0.42f
    val stroke = Stroke(width = if (groups.any { it in selectedMuscles }) 2.4.dp.toPx() else 1.2.dp.toPx())
    val cr = CornerRadius(corner.toPx())
    drawRoundRect(style.fill.copy(alpha = style.fill.alpha * alpha), topLeft, size, cr)
    drawRoundRect(style.stroke.copy(alpha = alpha), topLeft, size, cr, style = stroke)
  }

  val ponytail = Path().apply {
    moveTo(cx + w * 0.06f, h * 0.07f)
    quadraticTo(w * 0.67f, h * 0.065f, w * 0.68f, h * 0.115f)
    quadraticTo(w * 0.675f, h * 0.155f, w * 0.635f, h * 0.175f)
    quadraticTo(w * 0.625f, h * 0.135f, cx + w * 0.07f, h * 0.125f)
    close()
  }
  drawPath(ponytail, color = colors.elevated)
  drawPath(ponytail, color = colors.borderStrong, style = Stroke(1.2.dp.toPx()))

  drawCircle(colors.elevated, w * 0.105f, Offset(cx, h * 0.105f))
  drawCircle(colors.borderStrong, w * 0.105f, Offset(cx, h * 0.105f), style = Stroke(1.4.dp.toPx()))

  val backPath = Path().apply {
    moveTo(w * 0.27f, h * 0.21f)
    lineTo(w * 0.73f, h * 0.21f)
    lineTo(w * 0.67f, h * 0.385f)
    lineTo(w * 0.33f, h * 0.385f)
    close()
  }
  drawZonePath(s.back, backPath, 0.65f, MajorMuscleGroup.BACK)

  val deltAlpha = if (selectedMuscles.isEmpty() || MajorMuscleGroup.SHOULDERS in selectedMuscles) 1f else 0.42f
  val deltStroke = Stroke(width = if (MajorMuscleGroup.SHOULDERS in selectedMuscles) 2.4.dp.toPx() else 1.2.dp.toPx())
  listOf(Offset(w * 0.25f, h * 0.24f), Offset(w * 0.75f, h * 0.24f)).forEach { pt ->
    drawCircle(s.shoulders.fill.copy(alpha = s.shoulders.fill.alpha * deltAlpha), w * 0.09f, pt)
    drawCircle(s.shoulders.stroke.copy(alpha = deltAlpha), w * 0.09f, pt, style = deltStroke)
  }

  val chestPath = Path().apply {
    moveTo(w * 0.31f, h * 0.22f)
    quadraticTo(cx, h * 0.238f, w * 0.69f, h * 0.22f)
    quadraticTo(w * 0.68f, h * 0.295f, w * 0.64f, h * 0.35f)
    quadraticTo(cx, h * 0.338f, w * 0.36f, h * 0.35f)
    quadraticTo(w * 0.32f, h * 0.295f, w * 0.31f, h * 0.22f)
    close()
  }
  drawZonePath(s.chest, chestPath, 1f, MajorMuscleGroup.CHEST, MajorMuscleGroup.CARDIO)

  val corePath = Path().apply {
    moveTo(w * 0.36f, h * 0.365f)
    quadraticTo(cx, h * 0.356f, w * 0.64f, h * 0.365f)
    quadraticTo(w * 0.60f, h * 0.415f, w * 0.60f, h * 0.44f)
    quadraticTo(w * 0.605f, h * 0.49f, w * 0.675f, h * 0.545f)
    quadraticTo(cx, h * 0.562f, w * 0.325f, h * 0.545f)
    quadraticTo(w * 0.395f, h * 0.49f, w * 0.40f, h * 0.44f)
    quadraticTo(w * 0.40f, h * 0.415f, w * 0.36f, h * 0.365f)
    close()
  }
  drawZonePath(s.core, corePath, 1f, MajorMuscleGroup.CORE)

  listOf(w * 0.145f, w * 0.765f).forEach { x ->
    drawZoneBox(s.arms, Offset(x, h * 0.30f), Size(w * 0.09f, h * 0.135f), 4.5.dp, MajorMuscleGroup.BICEPS, MajorMuscleGroup.TRICEPS)
  }
  listOf(w * 0.13f, w * 0.795f).forEach { x ->
    drawZoneBox(s.forearms, Offset(x, h * 0.45f), Size(w * 0.075f, h * 0.125f), 4.dp, MajorMuscleGroup.FOREARMS)
  }

  val leftLeg = Path().apply {
    moveTo(w * 0.295f, h * 0.565f)
    lineTo(w * 0.465f, h * 0.58f)
    quadraticTo(w * 0.455f, h * 0.74f, w * 0.42f, h * 0.91f)
    lineTo(w * 0.335f, h * 0.91f)
    quadraticTo(w * 0.295f, h * 0.75f, w * 0.26f, h * 0.625f)
    quadraticTo(w * 0.265f, h * 0.58f, w * 0.295f, h * 0.565f)
    close()
  }
  val rightLeg = Path().apply {
    moveTo(w * 0.705f, h * 0.565f)
    quadraticTo(w * 0.735f, h * 0.58f, w * 0.74f, h * 0.625f)
    quadraticTo(w * 0.705f, h * 0.75f, w * 0.665f, h * 0.91f)
    lineTo(w * 0.58f, h * 0.91f)
    quadraticTo(w * 0.545f, h * 0.74f, w * 0.535f, h * 0.58f)
    close()
  }
  drawZonePath(s.legs, leftLeg, 1f, MajorMuscleGroup.LEGS)
  drawZonePath(s.legs, rightLeg, 1f, MajorMuscleGroup.LEGS)
}
