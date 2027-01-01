package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.HoldFillButton
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Shared above-anchor [PopupPositionProvider] clamping cleanly within window margins. */
internal class AboveAnchorTooltipPositionProvider(
  private val marginPx: Int,
  private val gapPx: Int,
  private val alignEnd: Boolean = false,
) : PopupPositionProvider {
  override fun calculatePosition(
    anchorBounds: IntRect,
    windowSize: IntSize,
    layoutDirection: LayoutDirection,
    popupContentSize: IntSize,
  ): IntOffset {
    val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
    val preferredX = if (alignEnd) {
      anchorBounds.right - popupContentSize.width
    } else {
      anchorBounds.left
    }
    val x = preferredX.coerceIn(marginPx, maxX)
    val aboveY = anchorBounds.top - popupContentSize.height - gapPx
    val maxY = (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx)
    val y = if (aboveY >= marginPx) {
      aboveY
    } else {
      (anchorBounds.bottom + gapPx).coerceAtMost(maxY)
    }
    return IntOffset(x, y)
  }
}

/**
 * Obsidian Forge floating tooltip shown when tapping a disabled pre-lock completion control
 * across Views 5, 7, and 8.
 */
@Composable
internal fun PreLockEffortTooltipPopup(
  showGoToEffort: Boolean,
  onGoToEffort: () -> Unit,
  onDismiss: () -> Unit,
  tagPrefix: String,
  caretAlignEnd: Boolean = true,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val density = LocalDensity.current
  val positionProvider = remember(density, caretAlignEnd) {
    with(density) {
      AboveAnchorTooltipPositionProvider(12.dp.roundToPx(), 4.dp.roundToPx(), alignEnd = caretAlignEnd)
    }
  }
  Popup(
    popupPositionProvider = positionProvider,
    onDismissRequest = onDismiss,
    properties = PopupProperties(focusable = false, dismissOnBackPress = true, dismissOnClickOutside = true),
  ) {
    Column(horizontalAlignment = if (caretAlignEnd) Alignment.End else Alignment.CenterHorizontally) {
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.md),
        color = colors.elevated,
        border = BorderStroke(1.dp, colors.xpSoftBorder),
        shadowElevation = 8.dp,
        modifier = Modifier
          .widthIn(max = 264.dp)
          .testTag("${tagPrefix}_tooltip"),
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Lock Session Effort to log sets",
              style = typography.labelSm,
              color = colors.xpHi,
              modifier = Modifier.weight(1f, fill = false),
            )
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
              Surface(
                onClick = onDismiss,
                shape = RoundedCornerShape(GitGoodRadii.xs),
                color = colors.interactive,
                modifier = Modifier
                  .size(22.dp)
                  .testTag("${tagPrefix}_dismiss"),
              ) {
                Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                  GitGoodIcon(GitGoodIconType.CLOSE, "Dismiss effort tooltip", tint = colors.xpHi, size = 12.dp)
                }
              }
            }
          }
          if (showGoToEffort) {
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
              Surface(
                onClick = onGoToEffort,
                shape = RoundedCornerShape(GitGoodRadii.sm),
                color = colors.xpSoftFill,
                border = BorderStroke(1.dp, colors.xpSoftBorder),
                modifier = Modifier.testTag("${tagPrefix}_go_to_effort"),
              ) {
                Text(
                  text = "Go to session effort",
                  style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
                  color = colors.xpHi,
                  modifier = Modifier.padding(PaddingValues(horizontal = 10.dp, vertical = 5.dp)),
                )
              }
            }
          }
        }
      }
      TooltipDownCaret(
        modifier = if (caretAlignEnd) Modifier.padding(end = 18.dp) else Modifier,
      )
    }
  }
}

@Composable
internal fun TooltipDownCaret(modifier: Modifier = Modifier) {
  val bubbleFill = GitGoodTheme.colors.elevated
  val caretBorder = GitGoodTheme.colors.xpSoftBorder
  Canvas(modifier = modifier.size(width = 12.dp, height = 6.dp)) {
    val fillPath = Path().apply {
      moveTo(0f, 0f)
      lineTo(size.width, 0f)
      lineTo(size.width / 2f, size.height)
      close()
    }
    drawPath(fillPath, color = bubbleFill)
    val borderPath = Path().apply {
      moveTo(0f, 0f)
      lineTo(size.width / 2f, size.height)
      lineTo(size.width, 0f)
    }
    drawPath(borderPath, color = caretBorder, style = Stroke(width = 1.dp.toPx()))
  }
}

@Composable
internal fun rememberCompleteBoxPopScale(trigger: Int): Animatable<Float, AnimationVector1D> {
  val scale = remember { Animatable(1f) }
  var lastConsumed by remember { mutableIntStateOf(trigger) }
  LaunchedEffect(trigger) {
    if (trigger > lastConsumed) {
      lastConsumed = trigger
      scale.snapTo(1f)
      scale.animateTo(1.14f, animationSpec = tween(100, easing = FastOutSlowInEasing))
      scale.animateTo(1f, animationSpec = tween(100, easing = FastOutSlowInEasing))
    }
  }
  return scale
}

/** Right-edge planned completion box with wave-cascade pop scale and pre-lock tooltip anchor. */
@Composable
internal fun PlannedSetCompleteBox(
  label: String,
  isEffortLocked: Boolean,
  isPrAnticipation: Boolean,
  isCurrentSet: Boolean,
  rowHoldProgress: Animatable<Float, AnimationVector1D>,
  completePopTrigger: Int,
  showPreLockTooltip: Boolean,
  showPreLockGoToEffort: Boolean,
  preLockTagPrefix: String,
  completeBoxTag: String,
  onCompleteAsPlanned: () -> Unit,
  onOpenCustomAchieved: () -> Unit,
  onDisabledCompleteTap: (() -> Unit)?,
  onGoToSessionEffort: () -> Unit,
  onDismissPreLockTooltip: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val popScale = rememberCompleteBoxPopScale(completePopTrigger)

  Box(
    modifier = Modifier.graphicsLayer {
      scaleX = popScale.value
      scaleY = popScale.value
    },
  ) {
    HoldFillButton(
      onHoldComplete = onCompleteAsPlanned,
      onShortTap = onOpenCustomAchieved,
      onDisabledTap = onDisabledCompleteTap,
      enabled = isEffortLocked,
      holdDurationMs = 450L,
      resetFillOnComplete = false,
      drawInternalFill = false,
      externalProgress = rowHoldProgress,
      containerColor = when {
        isPrAnticipation -> colors.legendarySoftFill
        isCurrentSet -> colors.xpSoftFill
        else -> colors.interactive
      },
      fillColor = if (isPrAnticipation) colors.legendary else colors.commit,
      borderColor = if (isPrAnticipation) colors.legendary else if (isCurrentSet) colors.xp else colors.borderStrong,
      contentColor = if (isPrAnticipation) colors.legendaryHi else colors.inkPrimary,
      cornerRadius = GitGoodRadii.sm,
      holdActionLabel = "Complete set as planned",
      shortTapActionLabel = "Custom achieved entry",
      modifier = Modifier
        .widthIn(min = 48.dp)
        .height(42.dp)
        .testTag(completeBoxTag),
    ) {
      Text(
        text = label,
        style = typography.monoTitleMd.copy(fontWeight = FontWeight.ExtraBold),
        modifier = Modifier.padding(horizontal = 8.dp),
      )
    }
    if (showPreLockTooltip && !isEffortLocked) {
      PreLockEffortTooltipPopup(
        showGoToEffort = showPreLockGoToEffort,
        onGoToEffort = onGoToSessionEffort,
        onDismiss = onDismissPreLockTooltip,
        tagPrefix = preLockTagPrefix,
        caretAlignEnd = true,
      )
    }
  }
}
