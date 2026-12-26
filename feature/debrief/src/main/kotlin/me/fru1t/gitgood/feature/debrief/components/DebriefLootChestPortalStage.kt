package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii

private const val CHEST_HOLD_MS = 850

/**
 * Unopened XP Loot Chest portal stage with zero pre-open chrome:
 * - Centered breathing [DebriefLootChest3D] (`164.dp`) on a subtle 3D vault floor grid
 * - White sheen wash while holding / primed
 * - Strict hold-only pointer gesture (`850ms` linear dissolve -> primed -> release opens;
 *   early release snaps lid smoothly shut in `220ms`), while retaining TalkBack/test click semantics.
 */
@Composable
internal fun LootChestPortalStage(
  lidAnim: Animatable<Float, AnimationVector1D>,
  primed: Boolean,
  onPrimedChange: (Boolean) -> Unit,
  enabled: Boolean,
  onReveal: () -> Unit,
) {
  val haptic = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val currentOnReveal by rememberUpdatedState(onReveal)
  val currentEnabled by rememberUpdatedState(enabled)
  val currentOnPrimedChange by rememberUpdatedState(onPrimedChange)

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(256.dp)
      .clip(RoundedCornerShape(GitGoodRadii.lg))
      .semantics(mergeDescendants = true) {
        role = Role.Button
        onLongClick(label = "Hold to open XP Loot Chest") {
          if (currentEnabled) {
            currentOnReveal()
            true
          } else {
            false
          }
        }
        onClick(label = "Open XP Loot Chest") {
          if (currentEnabled) {
            currentOnReveal()
            true
          } else {
            false
          }
        }
      }
      .pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          if (!currentEnabled) return@awaitEachGesture
          down.consume()

          var isPrimedLocal = false
          currentOnPrimedChange(false)
          val chargeJob = scope.launch {
            lidAnim.snapTo(0f)
            lidAnim.animateTo(0.56f, tween(CHEST_HOLD_MS, easing = LinearEasing))
            isPrimedLocal = true
            currentOnPrimedChange(true)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
          }

          var released = false
          val maxSlop = (viewConfiguration.touchSlop * 2.5f).coerceAtLeast(36f)
          while (true) {
            val ev = awaitPointerEvent()
            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
            if (!ch.pressed) {
              ch.consume()
              released = true
              break
            }
            if ((ch.position - down.position).getDistance() > maxSlop && !isPrimedLocal) {
              break
            }
            if (ch.position != ch.previousPosition) ch.consume()
          }

          chargeJob.cancel()
          if (released && isPrimedLocal) {
            currentOnPrimedChange(false)
            scope.launch { lidAnim.snapTo(1f) }
            currentOnReveal()
          } else {
            currentOnPrimedChange(false)
            scope.launch { lidAnim.animateTo(0f, tween(220, easing = SKILL_EASE)) }
          }
        }
      }
      .testTag("debrief_loot_reveal_button"),
    contentAlignment = Alignment.Center,
  ) {
    // White sheen wash across portal while holding / primed (deferred to Canvas draw)
    Canvas(modifier = Modifier.matchParentSize()) {
      val lid = lidAnim.value
      if (lid > 0.03f || primed) {
        val centerAlpha = if (primed) 0.52f else (lid * 0.72f).coerceAtMost(0.45f)
        drawRect(
          brush = Brush.radialGradient(
            colors = listOf(
              Color.White.copy(alpha = centerAlpha),
              Color(0xFFE0F2FE).copy(alpha = 0.22f),
              Color(0xFF38BDF8).copy(alpha = 0.06f),
              Color.Transparent,
            ),
          ),
        )
      }
    }

    // Subtle 3D vault floor perspective grid inside portal preview
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(82.dp)
        .align(Alignment.BottomCenter),
    ) {
      val w = size.width
      val h = size.height
      val vpX = w * 0.5f
      for (i in -4..4) {
        drawLine(
          color = Color(0xFF38BDF8).copy(alpha = 0.16f),
          start = Offset(vpX + i * w * 0.09f, 0f),
          end = Offset(vpX + i * w * 0.24f, h),
          strokeWidth = 1.dp.toPx(),
        )
      }
      for (r in 1..3) {
        val y = h * (r / 3f)
        drawLine(
          color = Color(0xFF94A3B8).copy(alpha = 0.12f),
          start = Offset(0f, y),
          end = Offset(w, y),
          strokeWidth = 1.dp.toPx(),
        )
      }
    }

    DebriefLootChest3D(
      lidOpenAmtProvider = { lidAnim.value },
      primed = primed,
      size = 164.dp,
    )
  }
}
