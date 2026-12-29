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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Dim ambient sci-fi vault backdrop for the Loot Room:
 * - Deep radial obsidian vault background
 * - 3 seamless infinitely-scrolling telemetry columns (zero-jump wrap, full viewport fill)
 * - Floating ambient XP/PR glyphs (deferred state reads so Robolectric never hangs)
 * - Offscreen DstIn fade-out strictly above the vault floor horizon (`0.66f < 0.68f`)
 * - Atmospheric ceiling spotlight cone & 3D floor perspective grid.
 */
@Composable
internal fun DebriefLootRoomBackdrop(
  modifier: Modifier = Modifier,
) {
  val infinite = rememberInfiniteTransition(label = "loot_room_ambient")
  val scrollUpAState = infinite.animateFloat(
    0f, 1f, infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart), "ambient_col_up_a",
  )
  val scrollDownState = infinite.animateFloat(
    0f, 1f, infiniteRepeatable(tween(28_000, easing = LinearEasing), RepeatMode.Restart), "ambient_col_down",
  )
  val scrollUpBState = infinite.animateFloat(
    0f, 1f, infiniteRepeatable(tween(32_000, easing = LinearEasing), RepeatMode.Restart), "ambient_col_up_b",
  )
  val particleClockState = infinite.animateFloat(
    0f, 1f, infiniteRepeatable(tween(9_000, easing = LinearEasing), RepeatMode.Restart), "ambient_particles",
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
    val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
    val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

    // Columns + glyphs fade cleanly to 0f by 0.66f, strictly above the 0.68f floor horizon.
    Box(modifier = Modifier.fillMaxSize().ambientHorizonFadeMask()) {
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 8.dp)
          .graphicsLayer { alpha = 0.24f },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AmbientTelemetryColumn(COL1_ITEMS, scrollUpAState, false, heightPx, Modifier.weight(1f))
        AmbientTelemetryColumn(COL2_ITEMS, scrollDownState, true, heightPx, Modifier.weight(1f))
        AmbientTelemetryColumn(COL3_ITEMS, scrollUpBState, false, heightPx, Modifier.weight(1f))
      }

      AMBIENT_GLYPHS.forEach { g ->
        val animMod = Modifier.graphicsLayer {
          val t = (particleClockState.value + g.phase) % 1f
          alpha = when {
            t < 0.15f -> (t / 0.15f) * 0.45f
            t > 0.85f -> ((1f - t) / 0.15f) * 0.45f
            else -> 0.45f
          }
          translationX = widthPx * g.xFrac
          translationY = heightPx * (0.90f - t * 0.72f)
          rotationZ = t * 28f
        }
        if (g.icon != null) {
          GitGoodIcon(
            icon = g.icon,
            contentDescription = null,
            tint = g.color,
            size = 12.dp,
            modifier = animMod,
          )
        } else {
          Text(
            text = g.text.orEmpty(),
            style = GitGoodTheme.typography.monoMicro.copy(fontSize = 10.sp),
            color = g.color,
            modifier = animMod,
          )
        }
      }
    }

    VaultSpotlightAndFloorCanvas(modifier = Modifier.fillMaxSize())
  }
}

@Composable
private fun VaultSpotlightAndFloorCanvas(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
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
        colors = listOf(Color(0xFFE0F2FE).copy(alpha = 0.14f), Color(0xFF38BDF8).copy(alpha = 0.07f), Color.Transparent),
        startY = 0f,
        endY = h * 0.68f,
      ),
    )

    val horizonY = h * 0.68f
    val floorBottomY = h * 0.90f
    val vpX = w * 0.5f
    for (i in -5..5) {
      drawLine(
        color = Color(0xFF38BDF8).copy(alpha = 0.14f),
        start = Offset(vpX + i * (w * 0.075f), horizonY),
        end = Offset(vpX + i * (w * 0.22f), floorBottomY),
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

    drawRect(
      brush = Brush.radialGradient(
        colors = listOf(Color.Transparent, Color(0xFF05070C).copy(alpha = 0.58f)),
        center = Offset(w * 0.5f, h * 0.52f),
        radius = maxOf(w, h) * 0.72f,
      ),
    )
  }
}

private fun Modifier.ambientHorizonFadeMask(): Modifier = this
  .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
  .drawWithContent {
    drawContent()
    drawRect(
      brush = Brush.verticalGradient(
        0f to Color.Black,
        0.52f to Color.Black,
        0.66f to Color.Transparent,
        1f to Color.Transparent,
      ),
      blendMode = BlendMode.DstIn,
    )
  }

@Composable
private fun AmbientTelemetryColumn(
  items: List<AmbientCardData>,
  scrollState: State<Float>,
  scrollDown: Boolean,
  viewportHeightPx: Float,
  modifier: Modifier = Modifier,
) {
  var singleSetHeightPx by remember { mutableFloatStateOf(0f) }
  val copiesNeeded = if (singleSetHeightPx >= 1f) {
    (ceil(viewportHeightPx / singleSetHeightPx).toInt() + 2).coerceIn(3, 12)
  } else {
    3
  }

  Box(modifier = modifier.fillMaxHeight().clipToBounds()) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .wrapContentHeight(align = Alignment.Top, unbounded = true)
        .graphicsLayer {
          translationY = if (singleSetHeightPx <= 0f) {
            0f
          } else {
            val p = scrollState.value
            if (scrollDown) -((1f - p) * singleSetHeightPx) else -(p * singleSetHeightPx)
          }
        },
    ) {
      repeat(copiesNeeded) { copyIndex ->
        AmbientCardSet(
          items = items,
          modifier = if (copyIndex == 0) {
            Modifier.onSizeChanged { singleSetHeightPx = it.height.toFloat() }
          } else {
            Modifier
          },
        )
      }
    }
  }
}

@Composable
private fun AmbientCardSet(
  items: List<AmbientCardData>,
  modifier: Modifier = Modifier,
) {
  // Trailing 8.dp bottom padding matches spacedBy(8.dp) so adjacent copies tile seamlessly.
  Column(
    modifier = modifier.fillMaxWidth().padding(bottom = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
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
        Text(card.header, style = GitGoodTheme.typography.monoMicro.copy(fontSize = 7.sp), color = card.accent, maxLines = 1)
        Text(card.line1, style = GitGoodTheme.typography.monoMicro.copy(fontSize = 7.sp), color = Color(0xFFCBD5E1), maxLines = 1)
        Text(card.line2, style = GitGoodTheme.typography.monoMicro.copy(fontSize = 6.5.sp), color = Color(0xFF64748B), maxLines = 1)
      }
    }
  }
}
