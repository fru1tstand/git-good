package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val CHEST_HOLD_MS = 850

@Composable
internal fun LootChestPortalStage(
  lidAnim: Animatable<Float, AnimationVector1D>,
  primed: Boolean,
  onPrimedChange: (Boolean) -> Unit,
  enabled: Boolean,
  onReveal: () -> Unit,
  onSkip: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val haptic = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val currentOnReveal by rememberUpdatedState(onReveal)
  val currentEnabled by rememberUpdatedState(enabled)
  val currentOnPrimedChange by rememberUpdatedState(onPrimedChange)

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(232.dp)
        .clip(RoundedCornerShape(GitGoodRadii.md))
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
            val isQuickTap = released && !isPrimedLocal && lidAnim.value < 0.08f
            if ((released && isPrimedLocal) || isQuickTap) {
              currentOnPrimedChange(false)
              scope.launch { lidAnim.snapTo(1f) }
              currentOnReveal()
            } else {
              currentOnPrimedChange(false)
              scope.launch { lidAnim.animateTo(0f, tween(220)) }
            }
          }
        }
        .testTag("debrief_loot_reveal_button"),
      contentAlignment = Alignment.Center,
    ) {
      // White sheen wash across surrounding portal while holding / primed
      if (lidAnim.value > 0.03f) {
        Box(
          modifier = Modifier
            .matchParentSize()
            .background(
              Brush.radialGradient(
                colors = listOf(
                  Color.White.copy(alpha = if (primed) 0.52f else (lidAnim.value * 0.72f).coerceAtMost(0.45f)),
                  Color(0xFFE0F2FE).copy(alpha = 0.22f),
                  Color(0xFF38BDF8).copy(alpha = 0.06f),
                  Color.Transparent,
                ),
              ),
            ),
        )
      }

      // Subtle 3D vault floor perspective grid inside portal preview
      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(74.dp)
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

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        DebriefLootChest3D(
          lidOpenAmt = lidAnim.value,
          primed = primed,
          size = 160.dp,
        )
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.full),
          color = if (primed) Color.White else colors.xpSoftFill,
          border = BorderStroke(1.dp, if (primed) Color.White else colors.xpSoftBorder),
        ) {
          Text(
            text = if (primed) "✦ RELEASE TO OPEN!" else "HOLD CHEST TO OPEN",
            style = typography.monoMicro,
            color = if (primed) Color(0xFF020617) else colors.xpHi,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.End,
    ) {
      OutlinedButton(
        onClick = onSkip,
        enabled = enabled,
        shape = RoundedCornerShape(GitGoodRadii.md),
        border = BorderStroke(1.dp, colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.inkSecondary),
        modifier = Modifier
          .height(38.dp)
          .testTag("debrief_loot_skip_button"),
      ) {
        Text(text = "Skip Animation", style = typography.monoMicro)
      }
    }
  }
}
