package me.fru1t.gitgood.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Direction of the internal fill progress bar on [HoldFillButton]. */
enum class HoldFillDirection {
  HORIZONTAL_LTR,
  HORIZONTAL_RTL,
  VERTICAL_BTT,
}

/**
 * Press-and-hold fill-progress button used for the right-edge `[6]` set completion box and
 * confirmation actions.
 *
 * Uses draw-phase progress rendering (`drawBehind`, zero layout thrashing) and consumes micro-drift
 * within generous thumb slop so parent `SwipeToDismissBox` or `LazyColumn` gestures never cancel
 * an intentional hold.
 */
@Composable
fun HoldFillButton(
  onHoldComplete: () -> Unit,
  modifier: Modifier = Modifier,
  onShortTap: (() -> Unit)? = null,
  onDisabledTap: (() -> Unit)? = null,
  holdDurationMs: Long = 450L,
  enabled: Boolean = true,
  resetFillOnComplete: Boolean = false,
  resetTrigger: Int = 0,
  fillDirection: HoldFillDirection = HoldFillDirection.HORIZONTAL_LTR,
  drawInternalFill: Boolean = true,
  externalProgress: Animatable<Float, AnimationVector1D>? = null,
  onHoldingChanged: ((Boolean) -> Unit)? = null,
  containerColor: Color = GitGoodTheme.colors.interactive,
  fillColor: Color = GitGoodTheme.colors.commit,
  borderColor: Color = GitGoodTheme.colors.borderStrong,
  contentColor: Color = GitGoodTheme.colors.inkPrimary,
  cornerRadius: Dp = GitGoodRadii.sm,
  holdActionLabel: String = "Hold to complete",
  shortTapActionLabel: String? = null,
  content: @Composable BoxScope.() -> Unit,
) {
  val colors = GitGoodTheme.colors
  val haptic = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val internalProgress = remember { Animatable(0f) }
  val progress = externalProgress ?: internalProgress
  var isPressed by remember { mutableStateOf(false) }

  val currentOnHoldComplete by rememberUpdatedState(onHoldComplete)
  val currentOnShortTap by rememberUpdatedState(onShortTap)
  val currentOnDisabledTap by rememberUpdatedState(onDisabledTap)
  val currentEnabled by rememberUpdatedState(enabled)
  val currentResetFillOnComplete by rememberUpdatedState(resetFillOnComplete)
  val currentOnHoldingChanged by rememberUpdatedState(onHoldingChanged)

  LaunchedEffect(resetTrigger, progress) {
    if (resetTrigger > 0) {
      progress.animateTo(0f, animationSpec = tween(durationMillis = 120))
    }
  }

  val pressScale by animateFloatAsState(
    targetValue = if (isPressed) 0.94f else 1f,
    animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing),
    label = "hold_fill_press_scale",
  )

  val shape = RoundedCornerShape(cornerRadius)
  val resolvedContainer = if (enabled) containerColor else colors.completed
  val resolvedBorder = if (enabled) borderColor else colors.border
  val resolvedContent = if (enabled) contentColor else colors.inkMuted

  Box(
    modifier = modifier
      .defaultMinSize(minWidth = 48.dp, minHeight = 44.dp)
      .graphicsLayer {
        scaleX = pressScale
        scaleY = pressScale
      }
      .clip(shape)
      .background(resolvedContainer)
      .drawBehind {
        if (!drawInternalFill) return@drawBehind
        val p = progress.value.coerceIn(0f, 1f)
        if (p <= 0.002f) return@drawBehind
        val (rectSpec, lineSpec) = when (fillDirection) {
          HoldFillDirection.HORIZONTAL_LTR -> {
            val w = size.width * p
            (Offset.Zero to Size(w, size.height)) to (Offset(w, 0f) to Offset(w, size.height))
          }
          HoldFillDirection.HORIZONTAL_RTL -> {
            val w = size.width * p
            val x = size.width - w
            (Offset(x, 0f) to Size(w, size.height)) to (Offset(x, 0f) to Offset(x, size.height))
          }
          HoldFillDirection.VERTICAL_BTT -> {
            val h = size.height * p
            val y = size.height - h
            (Offset(0f, y) to Size(size.width, h)) to (Offset(0f, y) to Offset(size.width, y))
          }
        }
        drawRect(color = fillColor.copy(alpha = 0.86f), topLeft = rectSpec.first, size = rectSpec.second)
        drawLine(
          color = Color.White.copy(alpha = 0.55f),
          start = lineSpec.first,
          end = lineSpec.second,
          strokeWidth = 1.5.dp.toPx(),
        )
      }
      .border(width = 1.dp, color = resolvedBorder, shape = shape)
      .semantics(mergeDescendants = true) {
        role = Role.Button
        if (!enabled) disabled()
        onLongClick(label = holdActionLabel) {
          if (currentEnabled) {
            currentOnHoldComplete()
            true
          } else {
            false
          }
        }
        if (onShortTap != null || (!enabled && onDisabledTap != null)) {
          onClick(label = shortTapActionLabel) {
            if (currentEnabled) {
              val tap = currentOnShortTap ?: return@onClick false
              tap()
              true
            } else {
              val disabledTap = currentOnDisabledTap ?: return@onClick false
              disabledTap()
              true
            }
          }
        }
      }
      .pointerInput(holdDurationMs, progress) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          if (!currentEnabled) {
            val disabledTap = currentOnDisabledTap ?: return@awaitEachGesture
            down.consume()
            val maxSlopPx = (viewConfiguration.touchSlop * 2.2f).coerceAtLeast(24f)
            var releasedCleanly = false
            var cancelledByDrift = false
            while (true) {
              val event = awaitPointerEvent()
              val change = event.changes.firstOrNull { it.id == down.id }
              if (change == null) {
                cancelledByDrift = true
                break
              }
              if (!change.pressed) {
                change.consume()
                releasedCleanly = true
                break
              }
              if ((change.position - down.position).getDistance() > maxSlopPx) {
                cancelledByDrift = true
                break
              }
              if (change.position != change.previousPosition) {
                change.consume()
              }
            }
            if (releasedCleanly && !cancelledByDrift) {
              disabledTap()
            }
            return@awaitEachGesture
          }
          down.consume()
          isPressed = true
          currentOnHoldingChanged?.invoke(true)

          var completed = false
          val duration = holdDurationMs.coerceAtLeast(1L).toInt()
          val fillJob = scope.launch {
            progress.snapTo(0f)
            progress.animateTo(
              targetValue = 1f,
              animationSpec = tween(durationMillis = duration, easing = LinearEasing),
            )
            completed = true
            isPressed = false
            currentOnHoldingChanged?.invoke(false)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            currentOnHoldComplete()
            if (currentResetFillOnComplete) {
              progress.animateTo(0f, animationSpec = tween(durationMillis = 120))
            }
          }

          var releasedCleanly = false
          var cancelledByDrift = false
          val maxSlopPx = (viewConfiguration.touchSlop * 2.2f).coerceAtLeast(24f)

          try {
            while (true) {
              val event = awaitPointerEvent()
              val change = event.changes.firstOrNull { it.id == down.id }
              if (change == null) {
                cancelledByDrift = true
                break
              }
              if (!change.pressed) {
                change.consume()
                releasedCleanly = true
                break
              }
              if (completed) {
                change.consume()
                continue
              }
              val drift = (change.position - down.position).getDistance()
              if (drift > maxSlopPx) {
                cancelledByDrift = true
                break
              }
              if (change.position != change.previousPosition) {
                change.consume()
              }
            }
          } finally {
            isPressed = false
            currentOnHoldingChanged?.invoke(false)
            if (!completed) {
              fillJob.cancel()
              scope.launch {
                progress.animateTo(0f, animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing))
              }
            }
          }
          if (!completed && releasedCleanly && !cancelledByDrift) {
            currentOnShortTap?.invoke()
          }
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    CompositionLocalProvider(LocalContentColor provides resolvedContent) {
      content()
    }
  }
}
