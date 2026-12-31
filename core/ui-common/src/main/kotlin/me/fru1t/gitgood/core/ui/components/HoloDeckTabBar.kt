package me.fru1t.gitgood.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private val HoloDeckEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val DeckRecessBg = Color(0xFF070A12)
private val PodBaseDark = Color(0xEB0F172A)

/** Tab specification for [HoloDeckTabBar]. */
@Immutable
data class HoloDeckTabItem(
  val id: String,
  val label: String,
  val accent: Color,
  val testTag: String,
  val icon: GitGoodIconType? = null,
  val count: Int? = null,
)

/**
 * Recessed N-tab Holo-Deck selector with a sliding holographic plasma pod highlight.
 *
 * Uses [animateFloatAsState] + [animateColorAsState] and defers translation to
 * `graphicsLayer {}` so Robolectric `waitForIdle()` settles cleanly without stalling.
 */
@Composable
fun HoloDeckTabBar(
  tabs: List<HoloDeckTabItem>,
  selectedTabId: String,
  onSelectTab: (String) -> Unit,
  modifier: Modifier = Modifier,
  compact: Boolean = false,
  dense: Boolean = false,
  enabled: Boolean = true,
) {
  if (tabs.isEmpty()) return

  val colors = GitGoodTheme.colors
  val activeIndex = tabs.indexOfFirst { it.id == selectedTabId }.coerceAtLeast(0)
  val activeAccent = tabs[activeIndex].accent
  val animatedIndex by animateFloatAsState(
    targetValue = activeIndex.toFloat(),
    animationSpec = tween(durationMillis = 300, easing = HoloDeckEase),
    label = "holo_deck_index",
  )
  val animatedAccent by animateColorAsState(
    targetValue = activeAccent,
    animationSpec = tween(durationMillis = 260),
    label = "holo_deck_accent",
  )

  val dockCorner = if (dense) GitGoodRadii.md else GitGoodRadii.lg
  val podCorner = if (dense) GitGoodRadii.sm else GitGoodRadii.md
  val dockShape = RoundedCornerShape(dockCorner)
  val podShape = RoundedCornerShape(podCorner)

  Box(
    modifier = modifier
      .fillMaxWidth()
      .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
      .clip(dockShape)
      .background(DeckRecessBg)
      .drawBehind {
        drawRect(
          brush = Brush.verticalGradient(
            colors = listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent),
            startY = 0f,
            endY = 12.dp.toPx(),
          ),
          size = Size(size.width, 12.dp.toPx()),
        )
      }
      .border(1.dp, colors.borderStrong, dockShape)
      .padding(if (dense) 3.dp else 4.dp),
  ) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
      val slotWidth = maxWidth / tabs.size
      val slotWidthPx = with(LocalDensity.current) { slotWidth.toPx() }

      Box(modifier = Modifier.matchParentSize()) {
        Box(
          modifier = Modifier
            .width(slotWidth)
            .fillMaxHeight()
            .graphicsLayer { translationX = animatedIndex * slotWidthPx }
            .drawBehind {
              val corner = podCorner.toPx()
              drawRoundRect(
                color = animatedAccent.copy(alpha = 0.24f),
                topLeft = Offset(-2.dp.toPx(), -2.dp.toPx()),
                size = Size(size.width + 4.dp.toPx(), size.height + 4.dp.toPx()),
                cornerRadius = CornerRadius(corner + 2.dp.toPx()),
              )
            }
            .clip(podShape)
            .background(
              Brush.linearGradient(
                colors = listOf(animatedAccent.copy(alpha = 0.22f), PodBaseDark),
              ),
            )
            .border(1.dp, animatedAccent.copy(alpha = 0.65f), podShape)
            .drawBehind {
              val inset = if (dense) 5.dp.toPx() else 7.5.dp.toPx()
              val topLineInset = if (dense) 6.dp.toPx() else 8.dp.toPx()
              val arm = if (dense) 4.5.dp.toPx() else 6.dp.toPx()
              val stroke = if (dense) 1.25.dp.toPx() else 1.5.dp.toPx()
              drawLine(
                color = animatedAccent.copy(alpha = 0.55f),
                start = Offset(topLineInset, 1.dp.toPx()),
                end = Offset(size.width - topLineInset, 1.dp.toPx()),
                strokeWidth = 1.dp.toPx(),
              )
              val reticles = Path().apply {
                moveTo(inset, inset + arm)
                lineTo(inset, inset)
                lineTo(inset + arm, inset)
                moveTo(size.width - inset - arm, size.height - inset)
                lineTo(size.width - inset, size.height - inset)
                lineTo(size.width - inset, size.height - inset - arm)
              }
              drawPath(
                path = reticles,
                color = animatedAccent,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
              )
            },
        )
      }

      Row(modifier = Modifier.fillMaxWidth()) {
        tabs.forEach { tab ->
          HoloDeckTabSlot(
            tab = tab,
            isActive = tab.id == tabs[activeIndex].id,
            compact = compact,
            dense = dense,
            enabled = enabled,
            podShape = podShape,
            onSelect = { onSelectTab(tab.id) },
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}

@Composable
private fun HoloDeckTabSlot(
  tab: HoloDeckTabItem,
  isActive: Boolean,
  compact: Boolean,
  dense: Boolean,
  enabled: Boolean,
  podShape: RoundedCornerShape,
  onSelect: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val hasHeaderBadge = tab.icon != null || tab.count != null
  val minHeight = when {
    dense -> 40.dp
    compact -> 42.dp
    else -> 52.dp
  }
  val verticalPadding = when {
    dense -> 4.dp
    compact -> 6.dp
    else -> 8.dp
  }
  val horizontalPadding = if (dense) 2.dp else 6.dp
  val labelStyle = if (dense) {
    typography.labelSm.copy(
      fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
    )
  } else {
    typography.bodyMd.copy(
      fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
    )
  }

  Box(
    modifier = modifier
      .defaultMinSize(minHeight = minHeight)
      .clip(podShape)
      .selectable(
        selected = isActive,
        enabled = enabled,
        role = Role.Tab,
        onClick = onSelect,
      )
      .padding(vertical = verticalPadding, horizontal = horizontalPadding)
      .testTag(tab.testTag),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      if (hasHeaderBadge) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(5.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (tab.icon != null) {
            GitGoodIcon(
              icon = tab.icon,
              contentDescription = null,
              tint = if (isActive) tab.accent else colors.inkMuted,
              size = 16.dp,
            )
          }
          if (tab.count != null) {
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(GitGoodRadii.xs))
                .background(
                  if (isActive) tab.accent.copy(alpha = 0.20f) else colors.interactive.copy(alpha = 0.55f),
                )
                .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
              Text(
                text = "${tab.count}",
                style = typography.monoLabelSm,
                color = if (isActive) tab.accent else colors.inkMuted,
                maxLines = 1,
              )
            }
          }
        }
      }
      Text(
        text = tab.label,
        style = labelStyle,
        color = if (isActive) Color.White else colors.inkSecondary,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
