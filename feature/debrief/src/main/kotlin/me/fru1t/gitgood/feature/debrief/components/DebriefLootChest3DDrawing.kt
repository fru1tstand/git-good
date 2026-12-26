package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

internal fun DrawScope.drawIsometricLootChest(
  clamped: Float,
  dissolveAmt: Float,
  holoLidOpacity: Float,
  whiteGlowStrength: Float,
  primed: Boolean,
  matrixClock: Float,
  idlePulse: Float = 0f,
) {
  val sx = size.width / 180f
  val sy = size.height / 158f
  fun pt(x: Float, y: Float) = Offset(x * sx, y * sy)
  fun poly(vararg coords: Pair<Float, Float>): Path = Path().apply {
    coords.forEachIndexed { idx, (x, y) ->
      if (idx == 0) moveTo(x * sx, y * sy) else lineTo(x * sx, y * sy)
    }
    close()
  }

  val pulseAlpha = (0.28f + idlePulse * 0.24f).coerceIn(0.28f, 0.52f)

  // Pedestal floor aura & shadow
  drawOval(
    brush = Brush.radialGradient(
      colors = listOf(
        if (whiteGlowStrength > 0.25f) {
          Color.White.copy(alpha = 0.55f)
        } else {
          Color(0xFF38BDF8).copy(alpha = pulseAlpha)
        },
        Color(0xFF38BDF8).copy(alpha = 0.10f + idlePulse * 0.06f),
        Color.Transparent,
      ),
      center = pt(90f, 136f),
      radius = 76f * sx,
    ),
    topLeft = pt(14f, 116f),
    size = Size(152f * sx, 40f * sy),
  )
  drawOval(
    color = Color.Black.copy(alpha = 0.68f),
    topLeft = pt(32f, 122f),
    size = Size(116f * sx, 24f * sy),
  )
  drawOval(
    color = (if (primed) Color.White else Color(0xFF38BDF8)).copy(
      alpha = if (primed) 0.85f else pulseAlpha,
    ),
    topLeft = pt(26f, 120f),
    size = Size(128f * sx, 28f * sy),
    style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f))),
  )

  // White-hot plasma beam cone flaring upward when dissolving / open
  if (whiteGlowStrength > 0.04f) {
    val conePath = poly(
      40f to 73f,
      140f to 73f,
      (188f + clamped * 20f) to (-68f - clamped * 28f),
      (-8f - clamped * 20f) to (-68f - clamped * 28f),
    )
    drawPath(
      path = conePath,
      brush = Brush.verticalGradient(
        colors = listOf(
          Color.Transparent,
          Color(0xFF38BDF8).copy(alpha = 0.14f * whiteGlowStrength),
          Color(0xFFE0F2FE).copy(alpha = 0.48f * whiteGlowStrength),
          Color.White.copy(alpha = 0.90f * whiteGlowStrength),
        ),
        startY = -68f * sy,
        endY = 76f * sy,
      ),
    )
    drawOval(
      color = Color.White.copy(alpha = 0.88f * whiteGlowStrength),
      topLeft = pt(48f - clamped * 6f, 64f - clamped * 2f),
      size = Size((84f + clamped * 12f) * sx, (22f + clamped * 5f) * sy),
    )
  }

  // Glowing interior cavity
  val cavityPath = poly(34f to 74f, 92f to 57f, 148f to 72f, 90f to 90f)
  drawPath(
    path = cavityPath,
    color = if (whiteGlowStrength > 0.15f) {
      Color.White.copy(alpha = (0.4f + whiteGlowStrength * 0.6f).coerceAtMost(1f))
    } else {
      Color(0xFF0B1324)
    },
  )
  drawPath(cavityPath, color = Color(0xFF7DD3FC), style = Stroke(width = 1.3.dp.toPx()))

  val trimBrush = Brush.linearGradient(
    colors = listOf(Color(0xFFE0F2FE), Color(0xFF38BDF8), Color(0xFF0284C7)),
  )

  // Front-left armored face
  val frontLeft = poly(34f to 74f, 90f to 90f, 90f to 134f, 34f to 116f)
  drawPath(
    path = frontLeft,
    brush = Brush.linearGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A), Color(0xFF090D16))),
  )
  drawPath(frontLeft, brush = trimBrush, style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))

  // Front-right armored face
  val frontRight = poly(90f to 90f, 148f to 72f, 148f to 114f, 90f to 134f)
  drawPath(
    path = frontRight,
    brush = Brush.linearGradient(listOf(Color(0xFF131B2E), Color(0xFF060911))),
  )
  drawPath(frontRight, brush = trimBrush, style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))

  // Recessed energy conduits
  val conduitTop = if (primed) Color.White else Color(0xFF38BDF8)
  val conduitBot = if (primed) Color(0xFFFDE047) else Color(0xFF38BDF8)
  drawLine(conduitTop.copy(alpha = 0.85f), pt(42f, 86f), pt(82f, 98f), 1.6.dp.toPx())
  drawLine(conduitBot.copy(alpha = 0.60f), pt(42f, 106f), pt(82f, 118f), 1.2.dp.toPx())
  drawLine(conduitTop.copy(alpha = 0.70f), pt(98f, 98f), pt(140f, 85f), 1.6.dp.toPx())
  drawLine(conduitBot.copy(alpha = 0.50f), pt(98f, 118f), pt(140f, 104f), 1.2.dp.toPx())

  // Chamfered corner clamps
  drawPath(poly(34f to 74f, 44f to 77f, 44f to 86f, 34f to 83f), Color(0xFF7DD3FC).copy(alpha = 0.8f))
  drawPath(poly(34f to 108f, 44f to 111f, 44f to 119f, 34f to 116f), Color(0xFF38BDF8).copy(alpha = 0.7f))
  drawPath(poly(138f to 75f, 148f to 72f, 148f to 81f, 138f to 84f), Color(0xFF7DD3FC).copy(alpha = 0.65f))
  drawPath(poly(138f to 109f, 148f to 106f, 148f to 114f, 138f to 117f), Color(0xFF38BDF8).copy(alpha = 0.55f))

  // Glowing hexagonal core lock
  val hexOuter = poly(90f to 87f, 101f to 95f, 101f to 107f, 90f to 115f, 79f to 107f, 79f to 95f)
  val hexInner = poly(90f to 93f, 96f to 97f, 96f to 104f, 90f to 108f, 84f to 104f, 84f to 97f)
  drawPath(hexOuter, Color(0xFF0B1324))
  drawPath(hexOuter, if (primed) Color.White else Color(0xFF7DD3FC), style = Stroke(width = 1.6.dp.toPx()))
  drawPath(hexInner, if (primed || clamped > 0.25f) Color.White else Color(0xFF38BDF8))

  // Virtual Hologram Wireframe Lid (lifts upward and dissolves as held)
  val liftY = -clamped * 16f
  val lidDash = if (clamped > 0.1f) PathEffect.dashPathEffect(floatArrayOf(8f, 5f)) else null
  val lidTop = poly(
    32f to (63f + liftY),
    92f to (43f + liftY),
    150f to (59f + liftY),
    90f to (79f + liftY),
  )
  val lidFrontL = poly(32f to (63f + liftY), 90f to (79f + liftY), 90f to (89f + liftY), 32f to (73f + liftY))
  val lidFrontR = poly(90f to (79f + liftY), 150f to (59f + liftY), 150f to (69f + liftY), 90f to (89f + liftY))
  drawPath(lidTop, Color(0xFF38BDF8).copy(alpha = 0.24f * holoLidOpacity))
  drawPath(lidTop, Color(0xFFE0F2FE).copy(alpha = holoLidOpacity), style = Stroke(width = 1.5.dp.toPx(), pathEffect = lidDash))
  drawPath(lidFrontL, Color(0xFF38BDF8).copy(alpha = 0.16f * holoLidOpacity))
  drawPath(lidFrontL, Color(0xFF7DD3FC).copy(alpha = holoLidOpacity), style = Stroke(width = 1.2.dp.toPx(), pathEffect = lidDash))
  drawPath(lidFrontR, Color(0xFF38BDF8).copy(alpha = 0.11f * holoLidOpacity))
  drawPath(lidFrontR, Color(0xFF7DD3FC).copy(alpha = holoLidOpacity), style = Stroke(width = 1.2.dp.toPx(), pathEffect = lidDash))
  drawLine(Color(0xFFE0F2FE).copy(alpha = 0.6f * holoLidOpacity), pt(62f, 53f + liftY), pt(120f, 69f + liftY), 1.dp.toPx())
  drawLine(Color(0xFFE0F2FE).copy(alpha = 0.6f * holoLidOpacity), pt(61f, 71f + liftY), pt(121f, 51f + liftY), 1.dp.toPx())
  drawPath(
    poly(91f to (54f + liftY), 101f to (60f + liftY), 91f to (66f + liftY), 81f to (60f + liftY)),
    Color.White.copy(alpha = 0.9f * holoLidOpacity),
  )

  // Rising Matrix Light Beams radiating upward as hologram lid breaks down
  if (dissolveAmt > 0.06f) {
    drawMatrixLightBeams(
      sx = sx,
      sy = sy,
      dissolveAmt = dissolveAmt,
      primed = primed,
      matrixClock = matrixClock,
    )
  }
}

private data class MatrixBeamSpec(
  val x: Float,
  val w: Float,
  val h: Float,
  val phase: Float,
  val color: Color,
)

private val MATRIX_BEAMS = listOf(
  MatrixBeamSpec(48f, 3.0f, 64f, 0.00f, Color(0xFFE0F2FE)),
  MatrixBeamSpec(62f, 5.0f, 86f, 0.15f, Color.White),
  MatrixBeamSpec(76f, 3.5f, 98f, 0.30f, Color(0xFFBAE6FD)),
  MatrixBeamSpec(90f, 6.0f, 110f, 0.08f, Color.White),
  MatrixBeamSpec(104f, 3.5f, 92f, 0.42f, Color(0xFFFDE68A)),
  MatrixBeamSpec(118f, 4.5f, 82f, 0.24f, Color.White),
  MatrixBeamSpec(131f, 3.0f, 60f, 0.52f, Color(0xFFBAE6FD)),
)

private fun DrawScope.drawMatrixLightBeams(
  sx: Float,
  sy: Float,
  dissolveAmt: Float,
  primed: Boolean,
  matrixClock: Float,
) {
  MATRIX_BEAMS.forEach { beam ->
    val p = (matrixClock + beam.phase) % 1f
    val riseY = (14f - p * 56f)
    val beamAlpha = when {
      p < 0.22f -> p / 0.22f
      else -> (1f - (p - 0.22f) / 0.78f).coerceAtLeast(0f)
    } * (if (primed) 0.92f else 0.70f) * dissolveAmt.coerceIn(0f, 1f)
    val bh = beam.h * dissolveAmt.coerceAtLeast(0.45f)
    val topY = (72f - bh + riseY) * sy
    drawRoundRect(
      color = beam.color.copy(alpha = beamAlpha),
      topLeft = Offset(beam.x * sx, topY),
      size = Size(beam.w * sx, bh * sy),
      cornerRadius = CornerRadius(2.dp.toPx()),
    )
    drawRect(
      color = Color.White.copy(alpha = beamAlpha),
      topLeft = Offset((beam.x - 1f) * sx, topY),
      size = Size((beam.w + 2f) * sx, 3f * sy),
    )
  }
}
