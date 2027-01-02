package me.fru1t.gitgood.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Shared Obsidian Forge stacked `Anchor × Boxed Reactive` metric pair, interactive when
 * click/long-click callbacks are supplied and pure read-only when callbacks are null.
 *
 * Uses unclipped outer `Box` wrappers around both metrics so overhanging tilted diagonal `"PR"`
 * corner pills and cascade pop scales render cleanly without clipping.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WorkoutSetMetricPair(
  anchorValue: String,
  anchorUnit: String,
  reactiveValue: String,
  reactiveUnit: String,
  modifier: Modifier = Modifier,
  isAnchorPinned: Boolean = false,
  isReactivePinned: Boolean = false,
  isAnchorPr: Boolean = false,
  isReactivePr: Boolean = false,
  isUnilateralSplit: Boolean = false,
  isTooLightReactive: Boolean = false,
  isDimmed: Boolean = false,
  anchorPopTrigger: Int = 0,
  reactivePopTrigger: Int = 0,
  anchorAnnotated: AnnotatedString? = null,
  anchorModifier: Modifier = Modifier,
  reactiveModifier: Modifier = Modifier,
  anchorPinDotModifier: Modifier = Modifier,
  reactivePinDotModifier: Modifier = Modifier,
  anchorPrModifier: Modifier = Modifier,
  reactivePrModifier: Modifier = Modifier,
  onAnchorClick: (() -> Unit)? = null,
  onReactiveClick: (() -> Unit)? = null,
  onReactiveLongClick: (() -> Unit)? = null,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val anchorPopScale = rememberPopScale(anchorPopTrigger)
  val reactivePopScale = rememberPopScale(reactivePopTrigger)

  val resolvedAnchorText = anchorAnnotated ?: if (
    anchorValue.contains("BW") && (anchorValue.contains(" + ") || anchorValue.contains(" - "))
  ) {
    UnitFormatters.formatBodyweightSpacing(anchorValue)
  } else {
    null
  }

  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    // Outer unclipped Box allows overhanging diagonal PR pill + pop scale without clipping.
    Box(
      modifier = Modifier.graphicsLayer {
        scaleX = anchorPopScale.value
        scaleY = anchorPopScale.value
      },
    ) {
      Box(
        modifier = Modifier
          .clip(RoundedCornerShape(GitGoodRadii.sm))
          .then(if (onAnchorClick != null) Modifier.clickable(onClick = onAnchorClick) else Modifier)
          .padding(horizontal = 6.dp, vertical = 4.dp)
          .then(anchorModifier),
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          val anchorStyle = typography.monoTitleMd.copy(fontWeight = FontWeight.ExtraBold)
          val anchorColor = when {
            isAnchorPinned -> colors.xpHi
            isDimmed -> colors.inkSecondary
            else -> colors.inkPrimary
          }
          if (resolvedAnchorText != null) {
            Text(text = resolvedAnchorText, style = anchorStyle, color = anchorColor, maxLines = 1, softWrap = false)
          } else {
            Text(text = anchorValue, style = anchorStyle, color = anchorColor, maxLines = 1, softWrap = false)
          }
          MetricUnitAndManualRow(
            unit = anchorUnit,
            unitColor = if (isAnchorPinned) colors.xp else colors.inkMuted,
            isPinned = isAnchorPinned,
            manualIconModifier = anchorPinDotModifier,
          )
        }
      }
      if (isAnchorPr) {
        DiagonalPrCornerPill(
          modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp).zIndex(10f).then(anchorPrModifier),
        )
      }
    }

    Text(text = "×", style = typography.monoBodyMd, color = colors.inkMuted)

    val reactiveContainer = when {
      isReactivePinned -> colors.xpSoftFill.copy(alpha = 0.25f)
      isUnilateralSplit -> colors.interactive
      else -> colors.interactive.copy(alpha = 0.55f)
    }
    val reactiveBorder = if (isReactivePinned || isUnilateralSplit) colors.xpSoftBorder else colors.border
    val reactiveInk = when {
      isTooLightReactive -> colors.legendaryHi
      isReactivePinned || isUnilateralSplit -> colors.xpHi
      isDimmed -> colors.inkSecondary
      else -> colors.inkPrimary
    }
    val reactiveInteraction = if (onReactiveClick != null || onReactiveLongClick != null) {
      Modifier.combinedClickable(onClick = { onReactiveClick?.invoke() }, onLongClick = onReactiveLongClick)
    } else {
      Modifier
    }

    // Outer unclipped Box keeps Surface's shape clip from slicing the diagonal PR corner pill.
    Box(
      modifier = Modifier.graphicsLayer {
        scaleX = reactivePopScale.value
        scaleY = reactivePopScale.value
      },
    ) {
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.sm),
        color = reactiveContainer,
        border = BorderStroke(1.dp, reactiveBorder),
        modifier = Modifier
          .defaultMinSize(minWidth = 50.dp)
          .clip(RoundedCornerShape(GitGoodRadii.sm))
          .then(reactiveInteraction)
          .then(reactiveModifier),
      ) {
        Box(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val reactiveStyle = when {
              reactiveValue.length >= 7 ->
                typography.monoTitleMd.copy(fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
              reactiveValue.contains('–') && reactiveValue.length >= 4 ->
                typography.monoTitleMd.copy(fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold)
              else -> typography.monoTitleMd.copy(fontWeight = FontWeight.ExtraBold)
            }
            Text(
              text = reactiveValue,
              style = reactiveStyle,
              color = reactiveInk,
              maxLines = 1,
              softWrap = false,
            )
            MetricUnitAndManualRow(
              unit = reactiveUnit,
              unitColor = when {
                isTooLightReactive -> colors.legendaryHi.copy(alpha = 0.85f)
                isReactivePinned -> colors.xp
                else -> colors.inkSecondary
              },
              isPinned = isReactivePinned,
              manualIconModifier = reactivePinDotModifier,
            )
          }
        }
      }
      if (isReactivePr) {
        DiagonalPrCornerPill(
          modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp).zIndex(10f).then(reactivePrModifier),
        )
      }
    }
  }
}

@Composable
internal fun rememberPopScale(trigger: Int): Animatable<Float, *> {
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

@Composable
private fun MetricUnitAndManualRow(
  unit: String,
  unitColor: Color,
  isPinned: Boolean,
  manualIconModifier: Modifier,
) {
  if (unit.isEmpty() && !isPinned) return
  Row(
    horizontalArrangement = Arrangement.spacedBy(3.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (unit.isNotEmpty()) {
      Text(
        text = unit,
        style = GitGoodTheme.typography.labelSm.copy(fontSize = 10.sp),
        color = unitColor,
        maxLines = 1,
        softWrap = false,
      )
    }
    if (isPinned) {
      GitGoodIcon(
        icon = GitGoodIconType.EFFORT_MANUAL,
        contentDescription = "Manual override",
        tint = GitGoodTheme.colors.xp,
        size = 11.dp,
        modifier = manualIconModifier,
      )
    }
  }
}

/** Tilted gold corner sticker pill (`"PR"` by default) anchored at top-right of an unclipped metric or chip. */
@Composable
fun DiagonalPrCornerPill(
  modifier: Modifier = Modifier,
  label: String = "PR",
) {
  val colors = GitGoodTheme.colors
  Surface(
    shape = RoundedCornerShape(GitGoodRadii.xs),
    color = colors.legendaryHi,
    shadowElevation = 2.dp,
    modifier = modifier.graphicsLayer { rotationZ = 14f },
  ) {
    Text(
      text = label,
      style = GitGoodTheme.typography.monoMicro.copy(
        fontSize = 8.5.sp,
        lineHeight = 10.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = 0.4.sp,
      ),
      color = colors.inkInverse,
      maxLines = 1,
      softWrap = false,
      modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
    )
  }
}
