package me.fru1t.gitgood.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

val SWIPE_DELETE_REVEAL_WIDTH = 92.dp
val SWIPE_DELETE_OVERSCROLL = 12.dp
private val SwipeRevealEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private const val SWIPE_LATCH_THRESHOLD = 0.96f

/**
 * Unclipped horizontal swipe-left reveal container for planned set rows.
 * Only full swipes (`>= 96%` of reveal width) latch open to expose the explicit Delete button;
 * swiping never auto-deletes on release.
 */
@Composable
fun SwipeRevealDeleteBox(
  itemKey: Any,
  enabled: Boolean,
  isRevealed: Boolean,
  onRevealChanged: (Boolean) -> Unit,
  onDeleteClick: () -> Unit,
  shape: RoundedCornerShape,
  deleteButtonTestTag: String,
  dismissScrimTestTag: String,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val density = LocalDensity.current
  val scope = rememberCoroutineScope()
  val revealWidthPx = remember(density) { with(density) { SWIPE_DELETE_REVEAL_WIDTH.toPx() } }
  val maxDragPx = remember(density) {
    with(density) { (SWIPE_DELETE_REVEAL_WIDTH + SWIPE_DELETE_OVERSCROLL).toPx() }
  }
  val offsetX = remember(itemKey) { Animatable(0f) }
  var showRail by remember(itemKey) { mutableStateOf(isRevealed) }

  val currentEnabled by rememberUpdatedState(enabled)
  val currentOnRevealChanged by rememberUpdatedState(onRevealChanged)
  val currentOnDeleteClick by rememberUpdatedState(onDeleteClick)

  LaunchedEffect(isRevealed, enabled) {
    if (enabled && isRevealed) {
      showRail = true
      offsetX.animateTo(-revealWidthPx, tween(durationMillis = 180, easing = SwipeRevealEasing))
    } else {
      offsetX.animateTo(0f, tween(durationMillis = 180, easing = SwipeRevealEasing))
      showRail = false
    }
  }

  Box(modifier = modifier.fillMaxWidth()) {
    if (showRail || (enabled && isRevealed)) {
      Box(
        modifier = Modifier
          .matchParentSize()
          .clip(shape)
          .graphicsLayer { alpha = (-offsetX.value / revealWidthPx).coerceIn(0f, 1f) }
          .background(colors.destructiveSoftFill)
          .padding(horizontal = 4.dp),
        contentAlignment = Alignment.CenterEnd,
      ) {
        Surface(
          onClick = {
            if (currentEnabled && isRevealed) {
              currentOnRevealChanged(false)
              currentOnDeleteClick()
            }
          },
          enabled = enabled && isRevealed,
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = colors.destructive,
          contentColor = colors.inkPrimary,
          modifier = Modifier
            .width(SWIPE_DELETE_REVEAL_WIDTH - 8.dp)
            .testTag(deleteButtonTestTag),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
          ) {
            Text(
              text = "🗑 Delete",
              style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
            )
          }
        }
      }
    }

    val settleDrag: () -> Unit = {
      val shouldOpen = currentEnabled && (-offsetX.value) >= revealWidthPx * SWIPE_LATCH_THRESHOLD
      currentOnRevealChanged(shouldOpen)
      scope.launch {
        offsetX.animateTo(
          targetValue = if (shouldOpen) -revealWidthPx else 0f,
          animationSpec = tween(durationMillis = 180, easing = SwipeRevealEasing),
        )
        if (!shouldOpen) showRail = false
      }
    }

    Box(
      modifier = Modifier
        .fillMaxWidth()
        .zIndex(1f)
        .graphicsLayer { translationX = offsetX.value }
        .pointerInput(itemKey) {
          detectHorizontalDragGestures(
            onHorizontalDrag = { change, dragAmount ->
              if (!currentEnabled) return@detectHorizontalDragGestures
              val current = offsetX.value
              if (current >= 0f && dragAmount >= 0f) return@detectHorizontalDragGestures
              val next = (current + dragAmount).coerceIn(-maxDragPx, 0f)
              if (next != current) {
                change.consume()
                if (next < -1f) showRail = true
                scope.launch { offsetX.snapTo(next) }
              }
            },
            onDragEnd = settleDrag,
            onDragCancel = settleDrag,
          )
        },
    ) {
      content()
      if (isRevealed && enabled) {
        Box(
          modifier = Modifier
            .matchParentSize()
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
              onClick = { currentOnRevealChanged(false) },
            )
            .testTag(dismissScrimTestTag),
        )
      }
    }
  }
}
