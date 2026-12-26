package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun WormholeRiftBanner(
  config: WormholeVisualConfig,
  riftHeightFraction: Float,
  windClock: Float,
  lipPhase: Float,
  paperProgress: Float,
  maxWidthPx: Float,
) {
  val typography = GitGoodTheme.typography
  val bannerHeight = (122f * riftHeightFraction).dp
  val haloAlpha = 0.50f * riftHeightFraction

  Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // 42dp top outer vertical bloom halo (matches CSS box-shadow: 0 0 42px cfg.glow)
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(42.dp)
        .testTag("wormhole_bloom_top")
        .background(
          Brush.verticalGradient(
            colors = listOf(Color.Transparent, config.glow.copy(alpha = haloAlpha)),
          ),
        ),
    )
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(bannerHeight)
        .clipToBounds()
        .background(
          Brush.horizontalGradient(
            colors = listOf(config.bgEdge, config.bgCenter, config.bgEdge),
          ),
        ),
      contentAlignment = Alignment.Center,
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        drawWindLinesAndParallaxParticles(
          config = config,
          windClock = windClock,
          lipPhase = lipPhase,
        )
      }

      val paper = evaluatePaperSmack(paperProgress, maxWidthPx)
      Row(
        modifier = Modifier
          .padding(horizontal = 16.dp)
          .graphicsLayer {
            translationX = paper.tx
            translationY = paper.ty
            scaleX = paper.sx
            scaleY = paper.sy
            rotationZ = paper.tiltDeg
            alpha = paper.alpha
          },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // Soft unclipped radial glow behind action glyph matching CSS drop-shadow(0 0 14px white)
        Box(
          modifier = Modifier.size(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val glowRadius = size.minDimension * 1.15f
            drawCircle(
              brush = Brush.radialGradient(
                colors = listOf(
                  Color.White.copy(alpha = 0.42f),
                  config.accentHi.copy(alpha = 0.22f),
                  Color.Transparent,
                ),
                center = center,
                radius = glowRadius,
              ),
              radius = glowRadius,
              center = center,
            )
            drawStateActionGlyph(
              kind = config.kind,
              color = Color.Black.copy(alpha = 0.55f),
              sizePx = size.minDimension,
            )
            translateGlowOffset(dx = 0f, dy = -1.5f) {
              drawStateActionGlyph(
                kind = config.kind,
                color = config.accentHi,
                sizePx = size.minDimension,
              )
            }
          }
        }
        // Layered drop shadow (0 2px 10px black + 0 0 22px glow)
        val baseLabelStyle = typography.displayLg.copy(
          fontSize = 24.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = (-0.5).sp,
        )
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = config.label,
            modifier = Modifier.clearAndSetSemantics {},
            style = baseLabelStyle.copy(
              shadow = Shadow(
                color = Color.Black.copy(alpha = 0.90f),
                offset = Offset(0f, 4f),
                blurRadius = 14f,
              ),
            ),
            color = Color.Transparent,
            maxLines = 1,
          )
          Text(
            text = config.label,
            style = baseLabelStyle.copy(
              shadow = Shadow(
                color = config.glow,
                offset = Offset.Zero,
                blurRadius = 28f,
              ),
            ),
            color = Color.White,
            maxLines = 1,
          )
        }
      }
    }
    // 42dp bottom outer vertical bloom halo
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(42.dp)
        .testTag("wormhole_bloom_bottom")
        .background(
          Brush.verticalGradient(
            colors = listOf(config.glow.copy(alpha = haloAlpha), Color.Transparent),
          ),
        ),
    )
  }
}

@Composable
internal fun WormholeSnapFlashLine(
  config: WormholeVisualConfig,
  snapFlashAlpha: Float,
) {
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(22.dp)
      .graphicsLayer {
        alpha = snapFlashAlpha
        scaleX = 1f + (1f - snapFlashAlpha) * 0.06f
      },
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(
              Color.Transparent,
              config.accent.copy(alpha = 0.45f),
              Color.Transparent,
            ),
          ),
        ),
    )
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(3.dp)
        .background(
          Brush.horizontalGradient(
            colors = listOf(
              Color.Transparent,
              config.accentHi,
              Color.White,
              config.accentHi,
              Color.Transparent,
            ),
          ),
        ),
    )
  }
}

private inline fun DrawScope.translateGlowOffset(
  dx: Float,
  dy: Float,
  block: () -> Unit,
) {
  drawContext.transform.translate(dx, dy)
  try {
    block()
  } finally {
    drawContext.transform.translate(-dx, -dy)
  }
}
