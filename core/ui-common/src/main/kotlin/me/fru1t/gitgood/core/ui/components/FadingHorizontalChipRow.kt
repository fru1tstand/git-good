package me.fru1t.gitgood.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val EDGE_FADE_ANIM_MS = 140

/**
 * Background-agnostic left/right edge fade using [CompositingStrategy.Offscreen] + [BlendMode.DstIn].
 * Each edge mask animates smoothly in/out based on [canScrollBackward] and [canScrollForward]
 * and vanishes completely at scroll boundaries.
 */
@Composable
fun Modifier.horizontalEdgeFade(
  canScrollBackward: Boolean,
  canScrollForward: Boolean,
  fadeWidth: Dp = 20.dp,
): Modifier {
  val leftAlpha by animateFloatAsState(
    targetValue = if (canScrollBackward) 1f else 0f,
    animationSpec = tween(durationMillis = EDGE_FADE_ANIM_MS),
    label = "horizontal_edge_fade_left",
  )
  val rightAlpha by animateFloatAsState(
    targetValue = if (canScrollForward) 1f else 0f,
    animationSpec = tween(durationMillis = EDGE_FADE_ANIM_MS),
    label = "horizontal_edge_fade_right",
  )
  return this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
      drawContent()
      val edgePx = fadeWidth.toPx().coerceAtMost(size.width * 0.45f)
      if (edgePx <= 0.5f) return@drawWithContent
      if (leftAlpha > 0.005f) {
        drawRect(
          brush = Brush.horizontalGradient(
            colors = listOf(Color.Black.copy(alpha = 1f - leftAlpha), Color.Black),
            startX = 0f,
            endX = edgePx,
          ),
          topLeft = Offset.Zero,
          size = Size(edgePx, size.height),
          blendMode = BlendMode.DstIn,
        )
      }
      if (rightAlpha > 0.005f) {
        val startX = (size.width - edgePx).coerceAtLeast(0f)
        drawRect(
          brush = Brush.horizontalGradient(
            colors = listOf(Color.Black, Color.Black.copy(alpha = 1f - rightAlpha)),
            startX = startX,
            endX = size.width,
          ),
          topLeft = Offset(startX, 0f),
          size = Size(edgePx, size.height),
          blendMode = BlendMode.DstIn,
        )
      }
    }
}

/** Convenience [horizontalEdgeFade] overload driven by a [LazyListState]. */
@Composable
fun Modifier.horizontalEdgeFade(
  state: LazyListState,
  fadeWidth: Dp = 20.dp,
): Modifier = horizontalEdgeFade(
  canScrollBackward = state.canScrollBackward,
  canScrollForward = state.canScrollForward,
  fadeWidth = fadeWidth,
)

/**
 * Convenience [horizontalEdgeFade] overload driven by a [ScrollState].
 * Chain this BEFORE `.horizontalScroll(state)` so the mask tracks viewport edges.
 */
@Composable
fun Modifier.horizontalEdgeFade(
  state: ScrollState,
  fadeWidth: Dp = 20.dp,
): Modifier = horizontalEdgeFade(
  canScrollBackward = state.canScrollBackward,
  canScrollForward = state.canScrollForward,
  fadeWidth = fadeWidth,
)

/** Horizontal [LazyRow] with dynamic [horizontalEdgeFade] masks at both scrollable boundaries. */
@Composable
fun FadingHorizontalChipRow(
  modifier: Modifier = Modifier,
  state: LazyListState = rememberLazyListState(),
  contentPadding: PaddingValues = PaddingValues(0.dp),
  horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(6.dp),
  fadeWidth: Dp = 20.dp,
  content: LazyListScope.() -> Unit,
) {
  LazyRow(
    state = state,
    contentPadding = contentPadding,
    horizontalArrangement = horizontalArrangement,
    modifier = modifier.horizontalEdgeFade(state = state, fadeWidth = fadeWidth),
    content = content,
  )
}

/**
 * Compact filter pill chip (`30dp` min height, tight padding) that disables Material 3's `48dp`
 * minimum touch-target expansion so horizontal and table-like filter bars stay sleek.
 */
@Composable
fun CompactFilterPillChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  leadingIcon: (@Composable () -> Unit)? = null,
  containerColor: Color = GitGoodTheme.colors.interactive,
  selectedContainerColor: Color = GitGoodTheme.colors.xpSoftFill,
  borderColor: Color = GitGoodTheme.colors.border,
  selectedBorderColor: Color = GitGoodTheme.colors.xpSoftBorder,
  contentColor: Color = GitGoodTheme.colors.inkSecondary,
  selectedContentColor: Color = GitGoodTheme.colors.xpHi,
) {
  val colors = GitGoodTheme.colors
  val resolvedContainer = when {
    !enabled && selected -> selectedContainerColor.copy(alpha = 0.72f)
    !enabled -> colors.completed
    selected -> selectedContainerColor
    else -> containerColor
  }
  val resolvedBorder = when {
    !enabled && selected -> selectedBorderColor
    !enabled -> colors.border.copy(alpha = 0.50f)
    selected -> selectedBorderColor
    else -> borderColor
  }
  val resolvedContent = when {
    !enabled && selected -> selectedContentColor
    !enabled -> colors.inkMuted
    selected -> selectedContentColor
    else -> contentColor
  }

  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Surface(
      onClick = onClick,
      enabled = enabled,
      shape = RoundedCornerShape(GitGoodRadii.full),
      color = resolvedContainer,
      border = BorderStroke(1.dp, resolvedBorder),
      modifier = modifier.heightIn(min = 30.dp),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (leadingIcon != null) {
          leadingIcon()
        }
        Text(
          text = label,
          style = GitGoodTheme.typography.labelSm,
          color = resolvedContent,
          maxLines = 1,
        )
      }
    }
  }
}
