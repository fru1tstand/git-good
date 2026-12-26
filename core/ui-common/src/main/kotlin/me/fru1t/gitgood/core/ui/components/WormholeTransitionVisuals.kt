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

/** Evaluates linear `0..1` title motion: `< 8%` hidden, `8%..20%` wind-in, `20%..80%` readable wipe, `80%..92%` wind-out. */
internal fun evaluatePaperSmack(p: Float, widthPx: Float): PaperSmackTransform = when {
  p < 0.08f -> PaperSmackTransform(
    tx = widthPx * 0.95f,
    ty = 0f,
    sx = 1.18f,
    sy = 0.92f,
    tiltDeg = -8f,
    alpha = 0f,
  )
  p < 0.20f -> {
    val t = (p - 0.08f) / 0.12f
    val inv = 1f - t
    val eased = 1f - inv * inv * inv
    PaperSmackTransform(
      tx = lerp(widthPx * 0.95f, 18f, eased),
      ty = 0f,
      sx = lerp(1.18f, 0.98f, eased),
      sy = lerp(0.92f, 1f, eased),
      tiltDeg = lerp(-8f, 1.5f, eased),
      alpha = (t * 2.2f).coerceIn(0f, 1f),
    )
  }
  p <= 0.80f -> {
    val t = (p - 0.20f) / 0.60f
    PaperSmackTransform(
      tx = lerp(18f, -18f, t),
      ty = lerp(-1.5f, 1.5f, t),
      sx = lerp(0.98f, 1.02f, t),
      sy = 1f,
      tiltDeg = lerp(1.5f, -2.5f, t),
      alpha = 1f,
    )
  }
  p <= 0.92f -> {
    val t = (p - 0.80f) / 0.12f
    val eased = t * t
    PaperSmackTransform(
      tx = lerp(-18f, -widthPx * 1.15f, eased),
      ty = 0f,
      sx = lerp(1.02f, 1.24f, eased),
      sy = lerp(1f, 0.9f, eased),
      tiltDeg = lerp(-2.5f, -12f, eased),
      alpha = (1f - t).coerceIn(0f, 1f),
    )
  }
  else -> PaperSmackTransform(
    tx = -widthPx * 1.15f,
    ty = 0f,
    sx = 1.24f,
    sy = 0.9f,
    tiltDeg = -12f,
    alpha = 0f,
  )
}

private data class WindParticleSpec(
  val topFrac: Float,
  val sizeDp: Float,
  val speedMul: Float,
  val phaseOffset: Float,
  val alpha: Float,
)

private val WIND_PARTICLES = listOf(
  WindParticleSpec(0.14f, 13f, 1.0f, 0.10f, 0.22f),
  WindParticleSpec(0.30f, 15f, 0.92f, 0.42f, 0.19f),
  WindParticleSpec(0.48f, 12f, 1.08f, 0.71f, 0.24f),
  WindParticleSpec(0.66f, 15f, 0.88f, 0.25f, 0.18f),
  WindParticleSpec(0.82f, 14f, 1.02f, 0.58f, 0.22f),
  WindParticleSpec(0.22f, 14f, 0.96f, 0.86f, 0.20f),
  WindParticleSpec(0.56f, 13f, 1.05f, 0.34f, 0.25f),
  WindParticleSpec(0.12f, 28f, 1.85f, 0.18f, 0.36f),
  WindParticleSpec(0.36f, 34f, 2.05f, 0.52f, 0.42f),
  WindParticleSpec(0.58f, 26f, 1.72f, 0.81f, 0.38f),
  WindParticleSpec(0.76f, 32f, 1.94f, 0.31f, 0.35f),
  WindParticleSpec(0.26f, 24f, 1.65f, 0.67f, 0.40f),
)

internal fun DrawScope.drawWindLinesAndParallaxParticles(
  config: WormholeVisualConfig,
  windClock: Float,
  lipPhase: Float,
) {
  val w = size.width
  val h = size.height

  val lineGap = 11.dp.toPx()
  var y = lineGap
  while (y < h) {
    drawLine(config.accent.copy(alpha = 0.14f), Offset(0f, y), Offset(w, y), 1.dp.toPx())
    y += lineGap
  }

  val innerGlowPx = 28.dp.toPx().coerceAtMost(h * 0.5f)
  if (innerGlowPx > 0.5f) {
    drawRect(
      brush = Brush.verticalGradient(listOf(config.glow.copy(alpha = 0.42f), Color.Transparent), 0f, innerGlowPx),
      topLeft = Offset.Zero,
      size = Size(w, innerGlowPx),
    )
    drawRect(
      brush = Brush.verticalGradient(listOf(Color.Transparent, config.glow.copy(alpha = 0.42f)), h - innerGlowPx, h),
      topLeft = Offset(0f, h - innerGlowPx),
      size = Size(w, innerGlowPx),
    )
  }

  WIND_PARTICLES.forEach { p ->
    val t = ((windClock * p.speedMul) + p.phaseOffset) % 1f
    val px = w + 48.dp.toPx() - t * (w + 112.dp.toPx())
    val py = h * p.topFrac + (sin((t * 6.283f).toDouble()).toFloat() * 3.dp.toPx())
    val sz = p.sizeDp.dp.toPx()
    val edgeFade = when {
      t < 0.08f -> t / 0.08f
      t > 0.90f -> (1f - t) / 0.10f
      else -> 1f
    }.coerceIn(0f, 1f)

    translate(left = px - sz / 2f, top = py - sz / 2f) {
      rotate(degrees = -(t * 360f), pivot = Offset(sz / 2f, sz / 2f)) {
        drawStateActionGlyph(config.kind, config.accentHi.copy(alpha = p.alpha * edgeFade), sz)
      }
    }
  }

  val lipJitter = lipPhase * 1.8.dp.toPx()
  val topLip = Path().apply {
    moveTo(0f, 1.5.dp.toPx())
    quadraticTo(w * 0.5f, 7.dp.toPx() + lipJitter, w, 1.5.dp.toPx())
  }
  val botLip = Path().apply {
    moveTo(0f, h - 1.5.dp.toPx())
    quadraticTo(w * 0.5f, h - 7.dp.toPx() - lipJitter, w, h - 1.5.dp.toPx())
  }
  listOf(topLip, botLip).forEach { lip ->
    drawPath(lip, color = config.accent.copy(alpha = 0.25f), style = Stroke(width = 10.dp.toPx()))
    drawPath(lip, color = config.accent.copy(alpha = 0.55f), style = Stroke(width = 5.dp.toPx()))
    drawPath(lip, color = config.accentHi, style = Stroke(width = 2.6.dp.toPx()))
  }
}

internal fun DrawScope.drawStateActionGlyph(
  kind: WormholeTransitionKind,
  color: Color,
  sizePx: Float,
) {
  when (kind) {
    WormholeTransitionKind.START_WORKOUT,
    WormholeTransitionKind.RESUME_WORKOUT,
    -> drawPath(trianglePath(sizePx * 0.22f, sizePx * 0.86f, sizePx * 0.15f, sizePx * 0.85f), color)

    WormholeTransitionKind.FAST_FORWARD -> {
      drawPath(trianglePath(sizePx * 0.12f, sizePx * 0.50f, sizePx * 0.20f, sizePx * 0.80f), color)
      drawPath(trianglePath(sizePx * 0.50f, sizePx * 0.88f, sizePx * 0.20f, sizePx * 0.80f), color)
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
      val strokeW = (sizePx * 0.10f).coerceAtLeast(1.5f)
      val innerW = (sizePx * 0.08f).coerceAtLeast(1.2f)
      val center = Offset(sizePx * 0.50f, sizePx * 0.52f)
      drawPath(cube, color, style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
      drawLine(color, Offset(sizePx * 0.14f, sizePx * 0.32f), center, innerW)
      drawLine(color, Offset(sizePx * 0.86f, sizePx * 0.32f), center, innerW)
      drawLine(color, center, Offset(sizePx * 0.50f, sizePx * 0.90f), innerW)
    }
  }
}

private fun trianglePath(xLeft: Float, xRight: Float, yTop: Float, yBottom: Float): Path = Path().apply {
  moveTo(xLeft, yTop)
  lineTo(xRight, (yTop + yBottom) * 0.5f)
  lineTo(xLeft, yBottom)
  close()
}

private fun lerp(start: Float, stop: Float, fraction: Float): Float =
  start + (stop - start) * fraction
