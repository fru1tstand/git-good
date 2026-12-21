package me.fru1t.gitgood.core.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import kotlin.math.sin

internal data class WormholeVisualConfig(
  val kind: WormholeTransitionKind,
  val label: String,
  val accent: Color,
  val accentHi: Color,
  val glow: Color,
  val bgEdge: Color,
  val bgCenter: Color,
)

internal fun WormholeTransitionKind.toVisualConfig(): WormholeVisualConfig = when (this) {
  WormholeTransitionKind.START_WORKOUT -> WormholeVisualConfig(
    kind = this,
    label = "START WORKOUT",
    accent = Color(0xFF22C55E),
    accentHi = Color(0xFF86EFAC),
    glow = Color(0x9922C55E),
    bgEdge = Color(0xFF061812),
    bgCenter = Color(0xFF0D2D21),
  )

  WormholeTransitionKind.RESUME_WORKOUT -> WormholeVisualConfig(
    kind = this,
    label = "RESUME WORKOUT",
    accent = Color(0xFFF59E0B),
    accentHi = Color(0xFFFDE68A),
    glow = Color(0x99F59E0B),
    bgEdge = Color(0xFF1E1306),
    bgCenter = Color(0xFF331F09),
  )

  WormholeTransitionKind.FAST_FORWARD -> WormholeVisualConfig(
    kind = this,
    label = "FAST FORWARD",
    accent = Color(0xFF38BDF8),
    accentHi = Color(0xFFBAE6FD),
    glow = Color(0x9938BDF8),
    bgEdge = Color(0xFF091326),
    bgCenter = Color(0xFF152142),
  )

  WormholeTransitionKind.DEBRIEF -> WormholeVisualConfig(
    kind = this,
    label = "DEBRIEF",
    accent = Color(0xFFFBBF24),
    accentHi = Color(0xFFFEF08A),
    glow = Color(0x99FBBF24),
    bgEdge = Color(0xFF1F1606),
    bgCenter = Color(0xFF332409),
  )
}

internal data class PaperSmackTransform(
  val tx: Float,
  val ty: Float,
  val sx: Float,
  val sy: Float,
  val tiltDeg: Float,
  val alpha: Float,
)

internal fun evaluatePaperSmack(p: Float, widthPx: Float): PaperSmackTransform {
  return when {
    p < 0.11f -> {
      val t = p / 0.11f
      PaperSmackTransform(
        tx = lerp(widthPx * 0.95f, 14f, t),
        ty = 0f,
        sx = lerp(1.18f, 0.95f, t),
        sy = lerp(0.92f, 1.06f, t),
        tiltDeg = lerp(-8f, 3f, t),
        alpha = t.coerceIn(0f, 1f),
      )
    }

    p < 0.79f -> {
      val t = (p - 0.11f) / 0.68f
      PaperSmackTransform(
        tx = lerp(14f, -18f, t),
        ty = if (t < 0.5f) -1.5f else 1.5f,
        sx = lerp(0.98f, 1.03f, t),
        sy = 1f,
        tiltDeg = lerp(1f, -3.5f, t),
        alpha = 1f,
      )
    }

    else -> {
      val t = ((p - 0.79f) / 0.21f).coerceIn(0f, 1f)
      PaperSmackTransform(
        tx = lerp(-18f, -widthPx * 1.15f, t),
        ty = 0f,
        sx = lerp(1.03f, 1.24f, t),
        sy = lerp(1f, 0.9f, t),
        tiltDeg = lerp(-3.5f, -12f, t),
        alpha = (1f - t).coerceIn(0f, 1f),
      )
    }
  }
}

private data class WindParticleSpec(
  val topFrac: Float,
  val sizeDp: Float,
  val speedMul: Float,
  val phaseOffset: Float,
  val alpha: Float,
  val spinSign: Float,
)

private val WIND_PARTICLES = listOf(
  // Far layer (smaller, dimmer, slower)
  WindParticleSpec(0.14f, 13f, 1.0f, 0.10f, 0.22f, -1f),
  WindParticleSpec(0.30f, 15f, 0.92f, 0.42f, 0.19f, -1f),
  WindParticleSpec(0.48f, 12f, 1.08f, 0.71f, 0.24f, -1f),
  WindParticleSpec(0.66f, 15f, 0.88f, 0.25f, 0.18f, -1f),
  WindParticleSpec(0.82f, 14f, 1.02f, 0.58f, 0.22f, -1f),
  WindParticleSpec(0.22f, 14f, 0.96f, 0.86f, 0.20f, -1f),
  WindParticleSpec(0.56f, 13f, 1.05f, 0.34f, 0.25f, -1f),
  // Near parallax layer (larger, brighter, faster)
  WindParticleSpec(0.12f, 28f, 1.85f, 0.18f, 0.36f, -1f),
  WindParticleSpec(0.36f, 34f, 2.05f, 0.52f, 0.42f, -1f),
  WindParticleSpec(0.58f, 26f, 1.72f, 0.81f, 0.38f, -1f),
  WindParticleSpec(0.76f, 32f, 1.94f, 0.31f, 0.35f, -1f),
  WindParticleSpec(0.26f, 24f, 1.65f, 0.67f, 0.40f, -1f),
)

internal fun DrawScope.drawWindLinesAndParallaxParticles(
  config: WormholeVisualConfig,
  windClock: Float,
  lipPhase: Float,
) {
  val w = size.width
  val h = size.height

  // Subtle horizontal wind speed lines
  val lineGap = 11.dp.toPx()
  var y = lineGap
  while (y < h) {
    drawLine(
      color = config.accent.copy(alpha = 0.14f),
      start = Offset(0f, y),
      end = Offset(w, y),
      strokeWidth = 1.dp.toPx(),
    )
    y += lineGap
  }

  // 28dp inner edge glow (matches CSS inset 0 0 28px cfg.glow)
  val innerGlowPx = 28.dp.toPx().coerceAtMost(h * 0.5f)
  if (innerGlowPx > 0.5f) {
    drawRect(
      brush = Brush.verticalGradient(
        colors = listOf(config.glow.copy(alpha = 0.42f), Color.Transparent),
        startY = 0f,
        endY = innerGlowPx,
      ),
      topLeft = Offset.Zero,
      size = Size(w, innerGlowPx),
    )
    drawRect(
      brush = Brush.verticalGradient(
        colors = listOf(Color.Transparent, config.glow.copy(alpha = 0.42f)),
        startY = h - innerGlowPx,
        endY = h,
      ),
      topLeft = Offset(0f, h - innerGlowPx),
      size = Size(w, innerGlowPx),
    )
  }

  // 2-layer parallax spinning icons flying right -> left
  WIND_PARTICLES.forEach { p ->
    val t = ((windClock * p.speedMul) + p.phaseOffset) % 1f
    val px = w + 48.dp.toPx() - t * (w + 112.dp.toPx())
    val py = h * p.topFrac + (sin((t * 6.283f).toDouble()).toFloat() * 3.dp.toPx())
    val sz = p.sizeDp.dp.toPx()
    val rot = p.spinSign * (t * 360f)
    val edgeFade = when {
      t < 0.08f -> t / 0.08f
      t > 0.90f -> (1f - t) / 0.10f
      else -> 1f
    }.coerceIn(0f, 1f)

    translate(left = px - sz / 2f, top = py - sz / 2f) {
      rotate(degrees = rot, pivot = Offset(sz / 2f, sz / 2f)) {
        drawStateActionGlyph(
          kind = config.kind,
          color = config.accentHi.copy(alpha = p.alpha * edgeFade),
          sizePx = sz,
        )
      }
    }
  }

  // Top & Bottom vibrating taut rubber-band energy lips
  val lipJitter = lipPhase * 1.8.dp.toPx()
  val topLip = Path().apply {
    moveTo(0f, 1.5.dp.toPx())
    quadraticTo(w * 0.5f, 7.dp.toPx() + lipJitter, w, 1.5.dp.toPx())
  }
  val botLip = Path().apply {
    moveTo(0f, h - 1.5.dp.toPx())
    quadraticTo(w * 0.5f, h - 7.dp.toPx() - lipJitter, w, h - 1.5.dp.toPx())
  }
  drawPath(topLip, color = config.accent.copy(alpha = 0.25f), style = Stroke(width = 10.dp.toPx()))
  drawPath(topLip, color = config.accent.copy(alpha = 0.55f), style = Stroke(width = 5.dp.toPx()))
  drawPath(topLip, color = config.accentHi, style = Stroke(width = 2.6.dp.toPx()))
  drawPath(botLip, color = config.accent.copy(alpha = 0.25f), style = Stroke(width = 10.dp.toPx()))
  drawPath(botLip, color = config.accent.copy(alpha = 0.55f), style = Stroke(width = 5.dp.toPx()))
  drawPath(botLip, color = config.accentHi, style = Stroke(width = 2.6.dp.toPx()))
}

internal fun DrawScope.drawStateActionGlyph(
  kind: WormholeTransitionKind,
  color: Color,
  sizePx: Float,
) {
  when (kind) {
    WormholeTransitionKind.START_WORKOUT,
    WormholeTransitionKind.RESUME_WORKOUT,
    -> {
      val path = Path().apply {
        moveTo(sizePx * 0.22f, sizePx * 0.15f)
        lineTo(sizePx * 0.86f, sizePx * 0.50f)
        lineTo(sizePx * 0.22f, sizePx * 0.85f)
        close()
      }
      drawPath(path, color = color)
    }

    WormholeTransitionKind.FAST_FORWARD -> {
      val left = Path().apply {
        moveTo(sizePx * 0.12f, sizePx * 0.20f)
        lineTo(sizePx * 0.50f, sizePx * 0.50f)
        lineTo(sizePx * 0.12f, sizePx * 0.80f)
        close()
      }
      val right = Path().apply {
        moveTo(sizePx * 0.50f, sizePx * 0.20f)
        lineTo(sizePx * 0.88f, sizePx * 0.50f)
        lineTo(sizePx * 0.50f, sizePx * 0.80f)
        close()
      }
      drawPath(left, color = color)
      drawPath(right, color = color)
    }

    WormholeTransitionKind.DEBRIEF -> {
      val cube = Path().apply {
        moveTo(sizePx * 0.50f, sizePx * 0.12f)
        lineTo(sizePx * 0.86f, sizePx * 0.32f)
        lineTo(sizePx * 0.86f, sizePx * 0.72f)
        lineTo(sizePx * 0.50f, sizePx * 0.90f)
        lineTo(sizePx * 0.14f, sizePx * 0.72f)
        lineTo(sizePx * 0.14f, sizePx * 0.32f)
        close()
      }
      drawPath(
        path = cube,
        color = color,
        style = Stroke(
          width = (sizePx * 0.10f).coerceAtLeast(1.5f),
          cap = StrokeCap.Round,
          join = StrokeJoin.Round,
        ),
      )
      drawLine(
        color = color,
        start = Offset(sizePx * 0.14f, sizePx * 0.32f),
        end = Offset(sizePx * 0.50f, sizePx * 0.52f),
        strokeWidth = (sizePx * 0.08f).coerceAtLeast(1.2f),
      )
      drawLine(
        color = color,
        start = Offset(sizePx * 0.86f, sizePx * 0.32f),
        end = Offset(sizePx * 0.50f, sizePx * 0.52f),
        strokeWidth = (sizePx * 0.08f).coerceAtLeast(1.2f),
      )
      drawLine(
        color = color,
        start = Offset(sizePx * 0.50f, sizePx * 0.52f),
        end = Offset(sizePx * 0.50f, sizePx * 0.90f),
        strokeWidth = (sizePx * 0.08f).coerceAtLeast(1.2f),
      )
    }
  }
}

private fun lerp(start: Float, stop: Float, fraction: Float): Float =
  start + (stop - start) * fraction
