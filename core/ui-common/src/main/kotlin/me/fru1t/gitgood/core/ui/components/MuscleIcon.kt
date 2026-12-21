package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Human-readable display name for each canonical [MajorMuscleGroup]. */
val MajorMuscleGroup.displayName: String
  get() = when (this) {
    MajorMuscleGroup.LEGS -> "Legs"
    MajorMuscleGroup.BACK -> "Back"
    MajorMuscleGroup.CHEST -> "Chest"
    MajorMuscleGroup.SHOULDERS -> "Shoulders"
    MajorMuscleGroup.CARDIO -> "Cardio"
    MajorMuscleGroup.CORE -> "Core"
    MajorMuscleGroup.TRICEPS -> "Triceps"
    MajorMuscleGroup.BICEPS -> "Biceps"
    MajorMuscleGroup.FOREARMS -> "Forearms"
  }

/** Compact label suited for radar axes and dense chips. */
val MajorMuscleGroup.shortLabel: String
  get() = when (this) {
    MajorMuscleGroup.LEGS -> "Legs"
    MajorMuscleGroup.BACK -> "Back"
    MajorMuscleGroup.CHEST -> "Chest"
    MajorMuscleGroup.SHOULDERS -> "Delts"
    MajorMuscleGroup.CARDIO -> "Cardio"
    MajorMuscleGroup.CORE -> "Core"
    MajorMuscleGroup.TRICEPS -> "Tris"
    MajorMuscleGroup.BICEPS -> "Bis"
    MajorMuscleGroup.FOREARMS -> "Grip"
  }

/**
 * Compact geometric Canvas glyph representing each of the 9 canonical [MajorMuscleGroup]s.
 */
@Composable
fun MuscleIcon(
  muscle: MajorMuscleGroup,
  modifier: Modifier = Modifier,
  tint: Color = GitGoodTheme.colors.xp,
  size: Dp = 20.dp,
) {
  Canvas(
    modifier = modifier
      .size(size)
      .semantics { contentDescription = muscle.displayName },
  ) {
    val w = this.size.width
    val h = this.size.height
    val stroke = Stroke(
      width = (minOf(w, h) * 0.11f).coerceAtLeast(1.4f),
      cap = StrokeCap.Round,
      join = StrokeJoin.Round,
    )
    when (muscle) {
      MajorMuscleGroup.CHEST -> drawChestGlyph(w, h, tint, stroke)
      MajorMuscleGroup.BACK -> drawBackGlyph(w, h, tint, stroke)
      MajorMuscleGroup.LEGS -> drawLegsGlyph(w, h, tint, stroke)
      MajorMuscleGroup.SHOULDERS -> drawShouldersGlyph(w, h, tint, stroke)
      MajorMuscleGroup.CARDIO -> drawCardioGlyph(w, h, tint, stroke)
      MajorMuscleGroup.CORE -> drawCoreGlyph(w, h, tint, stroke)
      MajorMuscleGroup.TRICEPS -> drawTricepsGlyph(w, h, tint, stroke)
      MajorMuscleGroup.BICEPS -> drawBicepsGlyph(w, h, tint, stroke)
      MajorMuscleGroup.FOREARMS -> drawForearmsGlyph(w, h, tint, stroke)
    }
  }
}

private fun DrawScope.drawChestGlyph(w: Float, h: Float, tint: Color, stroke: Stroke) {
  val path = Path().apply {
    moveTo(w * 0.14f, h * 0.28f)
    lineTo(w * 0.50f, h * 0.22f)
    lineTo(w * 0.86f, h * 0.28f)
    lineTo(w * 0.80f, h * 0.68f)
    lineTo(w * 0.50f, h * 0.78f)
    lineTo(w * 0.20f, h * 0.68f)
    close()
  }
  drawPath(path = path, color = tint.copy(alpha = 0.18f))
  drawPath(path = path, color = tint, style = stroke)
  drawLine(tint, Offset(w * 0.50f, h * 0.25f), Offset(w * 0.50f, h * 0.76f), stroke.width)
}

private fun DrawScope.drawBackGlyph(w: Float, h: Float, tint: Color, stroke: Stroke) {
  val vTaper = Path().apply {
    moveTo(w * 0.14f, h * 0.22f)
    lineTo(w * 0.50f, h * 0.34f)
    lineTo(w * 0.86f, h * 0.22f)
    lineTo(w * 0.68f, h * 0.82f)
    lineTo(w * 0.50f, h * 0.74f)
    lineTo(w * 0.32f, h * 0.82f)
    close()
  }
  drawPath(vTaper, color = tint.copy(alpha = 0.18f))
  drawPath(vTaper, color = tint, style = stroke)
  drawLine(tint, Offset(w * 0.50f, h * 0.34f), Offset(w * 0.50f, h * 0.74f), stroke.width)
}

private fun DrawScope.drawLegsGlyph(w: Float, h: Float, tint: Color, stroke: Stroke) {
  val left = Path().apply {
    moveTo(w * 0.22f, h * 0.16f)
    lineTo(w * 0.44f, h * 0.16f)
    lineTo(w * 0.40f, h * 0.84f)
    lineTo(w * 0.26f, h * 0.84f)
    close()
  }
  val right = Path().apply {
    moveTo(w * 0.56f, h * 0.16f)
    lineTo(w * 0.78f, h * 0.16f)
    lineTo(w * 0.74f, h * 0.84f)
    lineTo(w * 0.60f, h * 0.84f)
    close()
  }
  drawPath(left, color = tint.copy(alpha = 0.18f))
  drawPath(right, color = tint.copy(alpha = 0.18f))
  drawPath(left, color = tint, style = stroke)
  drawPath(right, color = tint, style = stroke)
}

private fun DrawScope.drawShouldersGlyph(w: Float, h: Float, tint: Color, stroke: Stroke) {
  val arc = Path().apply {
    moveTo(w * 0.14f, h * 0.72f)
    quadraticTo(w * 0.16f, h * 0.24f, w * 0.50f, h * 0.24f)
    quadraticTo(w * 0.84f, h * 0.24f, w * 0.86f, h * 0.72f)
  }
  drawPath(arc, color = tint, style = stroke)
  drawCircle(tint.copy(alpha = 0.22f), radius = w * 0.15f, center = Offset(w * 0.26f, h * 0.54f))
  drawCircle(tint, radius = w * 0.15f, center = Offset(w * 0.26f, h * 0.54f), style = stroke)
  drawCircle(tint.copy(alpha = 0.22f), radius = w * 0.15f, center = Offset(w * 0.74f, h * 0.54f))
  drawCircle(tint, radius = w * 0.15f, center = Offset(w * 0.74f, h * 0.54f), style = stroke)
}

private fun DrawScope.drawCardioGlyph(w: Float, h: Float, tint: Color, stroke: Stroke) {
  val heart = Path().apply {
    moveTo(w * 0.50f, h * 0.82f)
    cubicTo(w * 0.14f, h * 0.58f, w * 0.12f, h * 0.24f, w * 0.34f, h * 0.22f)
    cubicTo(w * 0.44f, h * 0.21f, w * 0.50f, h * 0.32f, w * 0.50f, h * 0.36f)
    cubicTo(w * 0.50f, h * 0.32f, w * 0.56f, h * 0.21f, w * 0.66f, h * 0.22f)
    cubicTo(w * 0.88f, h * 0.24f, w * 0.86f, h * 0.58f, w * 0.50f, h * 0.82f)
    close()
  }
  drawPath(heart, color = tint.copy(alpha = 0.22f))
  drawPath(heart, color = tint, style = stroke)
}

private fun DrawScope.drawCoreGlyph(w: Float, h: Float, tint: Color, stroke: Stroke) {
  val padX = w * 0.24f
  val padY = h * 0.16f
  val boxW = w * 0.52f
  val boxH = h * 0.68f
  val r = CornerRadius(w * 0.10f, w * 0.10f)
  drawRoundRect(tint.copy(alpha = 0.18f), Offset(padX, padY), Size(boxW, boxH), r)
  drawRoundRect(tint, Offset(padX, padY), Size(boxW, boxH), r, style = stroke)
  drawLine(tint, Offset(w * 0.50f, padY), Offset(w * 0.50f, padY + boxH), stroke.width)
  drawLine(tint, Offset(padX, h * 0.40f), Offset(padX + boxW, h * 0.40f), stroke.width)
  drawLine(tint, Offset(padX, h * 0.62f), Offset(padX + boxW, h * 0.62f), stroke.width)
}

private fun DrawScope.drawTricepsGlyph(w: Float, h: Float, tint: Color, stroke: Stroke) {
  val horseshoe = Path().apply {
    moveTo(w * 0.26f, h * 0.20f)
    lineTo(w * 0.26f, h * 0.56f)
    quadraticTo(w * 0.50f, h * 0.88f, w * 0.74f, h * 0.56f)
    lineTo(w * 0.74f, h * 0.20f)
  }
  drawPath(horseshoe, color = tint, style = stroke)
  drawLine(tint, Offset(w * 0.50f, h * 0.20f), Offset(w * 0.50f, h * 0.64f), stroke.width)
}

private fun DrawScope.drawBicepsGlyph(w: Float, h: Float, tint: Color, stroke: Stroke) {
  val arm = Path().apply {
    moveTo(w * 0.20f, h * 0.74f)
    lineTo(w * 0.26f, h * 0.34f)
    quadraticTo(w * 0.46f, h * 0.16f, w * 0.64f, h * 0.42f)
    quadraticTo(w * 0.78f, h * 0.44f, w * 0.82f, h * 0.74f)
    close()
  }
  drawPath(arm, color = tint.copy(alpha = 0.20f))
  drawPath(arm, color = tint, style = stroke)
}

private fun DrawScope.drawForearmsGlyph(w: Float, h: Float, tint: Color, stroke: Stroke) {
  val grip = Path().apply {
    moveTo(w * 0.32f, h * 0.18f)
    lineTo(w * 0.68f, h * 0.18f)
    lineTo(w * 0.60f, h * 0.82f)
    lineTo(w * 0.40f, h * 0.82f)
    close()
  }
  drawPath(grip, color = tint.copy(alpha = 0.20f))
  drawPath(grip, color = tint, style = stroke)
  drawLine(tint, Offset(w * 0.24f, h * 0.34f), Offset(w * 0.76f, h * 0.34f), stroke.width)
}
