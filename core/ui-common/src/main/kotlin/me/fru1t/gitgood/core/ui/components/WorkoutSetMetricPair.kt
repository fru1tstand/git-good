package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Shared Obsidian Forge stacked `Anchor × Boxed Reactive` metric pair, interactive when
 * click/long-click callbacks are supplied and pure read-only when callbacks are null.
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
  isUnilateralSplit: Boolean = false,
  isTooLightReactive: Boolean = false,
  isDimmed: Boolean = false,
  anchorModifier: Modifier = Modifier,
  reactiveModifier: Modifier = Modifier,
  anchorPinDotModifier: Modifier = Modifier,
  reactivePinDotModifier: Modifier = Modifier,
  onAnchorClick: (() -> Unit)? = null,
  onReactiveClick: (() -> Unit)? = null,
  onReactiveLongClick: (() -> Unit)? = null,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .clip(RoundedCornerShape(GitGoodRadii.sm))
        .then(if (onAnchorClick != null) Modifier.clickable(onClick = onAnchorClick) else Modifier)
        .padding(horizontal = 6.dp, vertical = 4.dp)
        .then(anchorModifier),
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = anchorValue,
          style = typography.monoTitleMd.copy(fontWeight = FontWeight.ExtraBold),
          color = when {
            isAnchorPinned -> colors.legendaryHi
            isDimmed -> colors.inkSecondary
            else -> colors.inkPrimary
          },
          maxLines = 1,
          softWrap = false,
        )
        if (anchorUnit.isNotEmpty()) {
          Text(
            text = anchorUnit,
            style = typography.labelSm.copy(fontSize = 10.sp),
            color = colors.inkMuted,
            maxLines = 1,
            softWrap = false,
          )
        }
      }
      if (isAnchorPinned) {
        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .size(6.dp)
            .clip(CircleShape)
            .background(colors.legendary)
            .then(anchorPinDotModifier),
        )
      }
    }

    Text(text = "×", style = typography.monoBodyMd, color = colors.inkMuted)

    val reactiveContainer = when {
      isReactivePinned -> colors.legendarySoftFill
      isUnilateralSplit -> colors.interactive
      else -> colors.interactive.copy(alpha = 0.55f)
    }
    val reactiveBorder = when {
      isReactivePinned -> colors.legendarySoftBorder
      isUnilateralSplit -> colors.xpSoftBorder
      else -> colors.border
    }
    val reactiveInk = when {
      isTooLightReactive -> colors.legendaryHi
      isReactivePinned -> colors.legendaryHi
      isUnilateralSplit -> colors.xpHi
      isDimmed -> colors.inkSecondary
      else -> colors.inkPrimary
    }
    val reactiveInteraction = if (onReactiveClick != null || onReactiveLongClick != null) {
      Modifier.combinedClickable(
        onClick = { onReactiveClick?.invoke() },
        onLongClick = onReactiveLongClick,
      )
    } else {
      Modifier
    }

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
          Text(
            text = reactiveValue,
            style = typography.monoTitleMd.copy(fontWeight = FontWeight.ExtraBold),
            color = reactiveInk,
            maxLines = 1,
            softWrap = false,
          )
          if (reactiveUnit.isNotEmpty()) {
            Text(
              text = reactiveUnit,
              style = typography.labelSm.copy(fontSize = 10.sp),
              color = if (isTooLightReactive) colors.legendaryHi.copy(alpha = 0.85f) else colors.inkSecondary,
              maxLines = 1,
              softWrap = false,
            )
          }
        }
        if (isReactivePinned) {
          Box(
            modifier = Modifier
              .align(Alignment.TopEnd)
              .size(6.dp)
              .clip(CircleShape)
              .background(colors.legendary)
              .then(reactivePinDotModifier),
          )
        }
      }
    }
  }
}
