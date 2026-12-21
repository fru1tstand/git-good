package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Computes normalized `[topFade, bottomFade]` strengths in `0f..1f` for a scrollable container,
 * returning `0f to 0f` when content fits within the viewport without scrolling.
 */
internal fun computeEdgeFadeStrengths(
  scrollOffsetPx: Float,
  remainingScrollPx: Float,
  rampDistancePx: Float,
): Pair<Float, Float> {
  if (scrollOffsetPx + remainingScrollPx <= 2f || rampDistancePx <= 0f) {
    return 0f to 0f
  }
  val top = (scrollOffsetPx / rampDistancePx).coerceIn(0f, 1f)
  val bottom = (remainingScrollPx / rampDistancePx).coerceIn(0f, 1f)
  return top to bottom
}

/** Tracks dynamic top/bottom scroll-edge fade strengths for a [ScrollState] viewport. */
@Composable
internal fun rememberScrollEdgeFade(
  scrollState: ScrollState,
  rampDistance: Dp = 28.dp,
): State<Pair<Float, Float>> {
  val rampPx = with(LocalDensity.current) { rampDistance.toPx() }
  return remember(scrollState, rampPx) {
    derivedStateOf {
      val maxScroll = scrollState.maxValue.toFloat().coerceAtLeast(0f)
      val current = scrollState.value.toFloat().coerceAtLeast(0f)
      computeEdgeFadeStrengths(
        scrollOffsetPx = current,
        remainingScrollPx = (maxScroll - current).coerceAtLeast(0f),
        rampDistancePx = rampPx,
      )
    }
  }
}

/** Tracks dynamic top/bottom scroll-edge fade strengths for a [LazyListState] viewport. */
@Composable
internal fun rememberLazyListEdgeFade(
  listState: LazyListState,
  rampDistance: Dp = 36.dp,
): State<Pair<Float, Float>> {
  val rampPx = with(LocalDensity.current) { rampDistance.toPx() }
  return remember(listState, rampPx) {
    derivedStateOf {
      val scrollOffsetPx = when {
        !listState.canScrollBackward -> 0f
        listState.firstVisibleItemIndex > 0 -> rampPx
        else -> listState.firstVisibleItemScrollOffset.toFloat().coerceAtLeast(0f)
      }
      val info = listState.layoutInfo
      val lastVisible = info.visibleItemsInfo.lastOrNull()
      val remainingScrollPx = when {
        !listState.canScrollForward || lastVisible == null -> 0f
        lastVisible.index < info.totalItemsCount - 1 -> rampPx
        else -> (lastVisible.offset + lastVisible.size - info.viewportEndOffset)
          .toFloat()
          .coerceAtLeast(0f)
      }
      computeEdgeFadeStrengths(
        scrollOffsetPx = scrollOffsetPx,
        remainingScrollPx = remainingScrollPx,
        rampDistancePx = rampPx,
      )
    }
  }
}

/**
 * Applies tight top/bottom fade-to-transparent edge masks using an offscreen compositing layer
 * and a [BlendMode.DstIn] vertical alpha gradient brush.
 *
 * Place BEFORE `verticalScroll(...)` on non-lazy scrollable containers so the mask tracks the
 * clipped viewport edges instead of the full content height.
 */
internal fun Modifier.verticalEdgeFadeMask(
  topFade: Float,
  bottomFade: Float,
  maxBandFraction: Float = 0.14f,
  maxBandHeight: Dp = 28.dp,
): Modifier {
  val clampedTop = topFade.coerceIn(0f, 1f)
  val clampedBottom = bottomFade.coerceIn(0f, 1f)
  if (clampedTop <= 0.01f && clampedBottom <= 0.01f) return this

  return this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
      drawContent()
      val h = size.height
      if (h <= 0f) return@drawWithContent
      val maxBandPx = minOf(h * maxBandFraction, maxBandHeight.toPx())
      val topStop = ((clampedTop * maxBandPx) / h).coerceIn(0f, 0.45f)
      val bottomStop = (1f - (clampedBottom * maxBandPx) / h).coerceIn(0.55f, 1f)
      val topAlpha = (1f - clampedTop).coerceIn(0f, 1f)
      val bottomAlpha = (1f - clampedBottom).coerceIn(0f, 1f)

      val stops = buildList {
        if (clampedTop > 0.01f && topStop > 0.001f) {
          add(0f to Color.Black.copy(alpha = topAlpha))
          add(topStop to Color.Black)
        } else {
          add(0f to Color.Black)
        }
        if (clampedBottom > 0.01f && bottomStop < 0.999f) {
          add(bottomStop to Color.Black)
          add(1f to Color.Black.copy(alpha = bottomAlpha))
        } else {
          add(1f to Color.Black)
        }
      }
      drawRect(
        brush = Brush.verticalGradient(colorStops = stops.toTypedArray()),
        blendMode = BlendMode.DstIn,
      )
    }
}
