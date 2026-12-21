package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Dim ambient sci-fi vault backdrop for the Overwatch-style Loot Room:
 * - Deep radial obsidian vault background
 * - 3 seamless infinitely-scrolling telemetry columns (commits, set log, skills, curves, PR matrix)
 * - Floating ambient XP/PR glyphs
 * - Atmospheric ceiling spotlight cone & 3D floor perspective grid.
 */
@Composable
internal fun DebriefLootRoomBackdrop(
  modifier: Modifier = Modifier,
) {
  val infinite = rememberInfiniteTransition(label = "loot_room_ambient")
  val scrollUpA by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart),
    label = "ambient_col_up_a",
  )
  val scrollDown by infinite.animateFloat(
    initialValue = 1f,
    targetValue = 0f,
    animationSpec = infiniteRepeatable(tween(28_000, easing = LinearEasing), RepeatMode.Restart),
    label = "ambient_col_down",
  )
  val scrollUpB by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(32_000, easing = LinearEasing), RepeatMode.Restart),
    label = "ambient_col_up_b",
  )
  val particleClock by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(9_000, easing = LinearEasing), RepeatMode.Restart),
    label = "ambient_particles",
  )

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .background(
        Brush.radialGradient(
          colors = listOf(Color(0xFF151B30), Color(0xFF0B0F1A), Color(0xFF05070C)),
          radius = 1200f,
        ),
      ),
  ) {
    val density = LocalDensity.current
    val trackHeightPx = with(density) { 420.dp.toPx() }

    // 3 dim infinitely scrolling telemetry columns
    Row(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 8.dp)
        .graphicsLayer { alpha = 0.24f },
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      AmbientTelemetryColumn(
        items = COL1_ITEMS,
        scrollFraction = scrollUpA,
        trackHeightPx = trackHeightPx,
        modifier = Modifier.weight(1f),
      )
      AmbientTelemetryColumn(
        items = COL2_ITEMS,
        scrollFraction = scrollDown,
        trackHeightPx = trackHeightPx,
        modifier = Modifier.weight(1f),
      )
      AmbientTelemetryColumn(
        items = COL3_ITEMS,
        scrollFraction = scrollUpB,
        trackHeightPx = trackHeightPx,
        modifier = Modifier.weight(1f),
      )
    }

    // Floating ambient glyphs
    val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
    val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
    AMBIENT_GLYPHS.forEach { g ->
      val t = (particleClock + g.phase) % 1f
      val alpha = when {
        t < 0.15f -> (t / 0.15f) * 0.45f
        t > 0.85f -> ((1f - t) / 0.15f) * 0.45f
        else -> 0.45f
      }
      Text(
        text = g.text,
        style = GitGoodTheme.typography.monoMicro.copy(fontSize = 10.sp),
        color = g.color.copy(alpha = alpha),
        modifier = Modifier.graphicsLayer {
          translationX = widthPx * g.xFrac
          translationY = heightPx * (0.90f - t * 0.72f)
          rotationZ = t * 28f
        },
      )
    }

    // Feathered ceiling spotlight cone + 3D vault floor perspective grid + edge vignette
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height

      // Ceiling spotlight cone
      val cone = Path().apply {
        moveTo(w * 0.36f, 0f)
        lineTo(w * 0.64f, 0f)
        lineTo(w * 0.94f, h * 0.68f)
        lineTo(w * 0.06f, h * 0.68f)
        close()
      }
      drawPath(
        path = cone,
        brush = Brush.verticalGradient(
          colors = listOf(
            Color(0xFFE0F2FE).copy(alpha = 0.14f),
            Color(0xFF38BDF8).copy(alpha = 0.07f),
            Color.Transparent,
          ),
          startY = 0f,
          endY = h * 0.68f,
        ),
      )

      // 3D perspective vault floor grid behind bottom chest
      val horizonY = h * 0.68f
      val floorBottomY = h * 0.90f
      val vpX = w * 0.5f
      for (i in -5..5) {
        val topX = vpX + i * (w * 0.075f)
        val botX = vpX + i * (w * 0.22f)
        drawLine(
          color = Color(0xFF38BDF8).copy(alpha = 0.14f),
          start = Offset(topX, horizonY),
          end = Offset(botX, floorBottomY),
          strokeWidth = 1.dp.toPx(),
        )
      }
      for (row in 1..6) {
        val frac = (row / 6f) * (row / 6f)
        val y = horizonY + (floorBottomY - horizonY) * frac
        drawLine(
          color = Color(0xFF94A3B8).copy(alpha = 0.14f * frac),
          start = Offset(0f, y),
          end = Offset(w, y),
          strokeWidth = 1.dp.toPx(),
        )
      }

      // Gentle radial edge vignette
      drawRect(
        brush = Brush.radialGradient(
          colors = listOf(
            Color.Transparent,
            Color(0xFF05070C).copy(alpha = 0.58f),
          ),
          center = Offset(w * 0.5f, h * 0.52f),
          radius = maxOf(w, h) * 0.72f,
        ),
      )
    }
  }
}

@Composable
private fun AmbientTelemetryColumn(
  items: List<AmbientCardData>,
  scrollFraction: Float,
  trackHeightPx: Float,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .fillMaxHeight()
      .clipToBounds(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .graphicsLayer { translationY = -scrollFraction * trackHeightPx },
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      repeat(2) {
        items.forEach { card ->
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .background(Color(0xFF0F172A).copy(alpha = 0.65f))
              .border(1.dp, card.accent.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
              .padding(7.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Text(
              text = card.header,
              style = GitGoodTheme.typography.monoMicro.copy(fontSize = 7.sp),
              color = card.accent,
              maxLines = 1,
            )
            Text(
              text = card.line1,
              style = GitGoodTheme.typography.monoMicro.copy(fontSize = 7.sp),
              color = Color(0xFFCBD5E1),
              maxLines = 1,
            )
            Text(
              text = card.line2,
              style = GitGoodTheme.typography.monoMicro.copy(fontSize = 6.5.sp),
              color = Color(0xFF64748B),
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}

private data class AmbientCardData(
  val header: String,
  val line1: String,
  val line2: String,
  val accent: Color,
)

private val COL1_ITEMS = listOf(
  AmbientCardData("GIT COMMITS", "46 commits · 13wk", "Streak Active 🔥", Color(0xFF22C55E)),
  AmbientCardData("SET LOG · LIVE", "Top Set PR 🏆", "Clean Reps ✓", Color(0xFF38BDF8)),
  AmbientCardData("BRANCH CYCLE", "Upper / Lower", "Sequence Intact", Color(0xFFA78BFA)),
  AmbientCardData("CAPACITY LAB", "Freshness Updated", "Sub-Regions +4%", Color(0xFFFBBF24)),
  AmbientCardData("SEASON REWIND", "Quarterly Archive", "Peak Overload", Color(0xFF38BDF8)),
)

private val COL2_ITEMS = listOf(
  AmbientCardData("SKILLS MATRIX", "Chest · Back · Legs", "XP Banked ✦", Color(0xFF38BDF8)),
  AmbientCardData("STRENGTH CURVE", "A₁ Calibrated", "1r → 30r Curve", Color(0xFFFBBF24)),
  AmbientCardData("BALANCE 9-AXIS", "Nonagon Synced", "Target 1.0× Ring", Color(0xFF22C55E)),
  AmbientCardData("CALIBRATION", "Clamped ±5%", "kₑ Refined", Color(0xFF4ADE80)),
  AmbientCardData("ATHLETE TRACK", "Season & Lifetime", "Level Progress", Color(0xFFC084FC)),
)

private val COL3_ITEMS = listOf(
  AmbientCardData("PULL FAMILY", "Leverage sₑ Sync", "History Mapped", Color(0xFFC084FC)),
  AmbientCardData("SQUAT FAMILY", "MSI Index Live", "Unilateral L/R", Color(0xFF94A3B8)),
  AmbientCardData("CONSISTENCY", "Momentum Bonus", "Zero Decay", Color(0xFF22C55E)),
  AmbientCardData("PR MATRIX", "Crit Multiplier", "Overload Logged", Color(0xFFFBBF24)),
  AmbientCardData("TONNAGE LAB", "Effective Volume", "Commit Finalized", Color(0xFF38BDF8)),
)

private data class AmbientGlyph(
  val xFrac: Float,
  val text: String,
  val color: Color,
  val phase: Float,
)

private val AMBIENT_GLYPHS = listOf(
  AmbientGlyph(0.10f, "+XP", Color(0xFF38BDF8), 0.00f),
  AmbientGlyph(0.28f, "🏆", Color(0xFFFBBF24), 0.18f),
  AmbientGlyph(0.46f, "⚡", Color(0xFFFDE047), 0.36f),
  AmbientGlyph(0.64f, "✦", Color(0xFFC084FC), 0.54f),
  AmbientGlyph(0.82f, "🔥", Color(0xFFFB923C), 0.72f),
  AmbientGlyph(0.20f, "+PR", Color(0xFFFBBF24), 0.85f),
)
