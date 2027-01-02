package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Obsidian Forge summary card for a workout template with configurable trailing chrome,
 * muscle-set chips, and optional docked footer slot.
 */
@Composable
fun ObsidianWorkoutSummaryCard(
  item: WorkoutSummaryCardData,
  enabled: Boolean,
  tagPrefix: String,
  onClick: (() -> Unit)?,
  trailingContent: (@Composable RowScope.() -> Unit)? = null,
  isHighlighted: Boolean = false,
  footerContent: (@Composable ColumnScope.() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val container = if (isHighlighted) colors.commitSoftFill else colors.card
  val border = when {
    item.isPreselected -> colors.xp
    isHighlighted -> colors.commitSoftBorder
    else -> colors.border
  }

  ObsidianCard(
    onClick = if (enabled && onClick != null) onClick else null,
    modifier = modifier
      .fillMaxWidth()
      .testTag(tagPrefix),
    containerColor = container,
    borderColor = border,
    borderWidth = if (isHighlighted || item.isPreselected) 1.5.dp else 1.dp,
    cornerRadius = GitGoodRadii.md,
    contentPadding = if (footerContent == null) PaddingValues(12.dp) else PaddingValues(0.dp),
  ) {
    Column(
      modifier = if (footerContent == null) Modifier else Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (item.isPreselected) "${item.name} (Selected)" else item.name,
              style = typography.titleMd,
              color = colors.inkPrimary,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier
                .weight(1f, fill = false)
                .testTag("${tagPrefix}_name"),
            )
            if (item.hasMuscleSlots) {
              Surface(
                shape = RoundedCornerShape(GitGoodRadii.xs),
                color = colors.xpSoftFill,
                border = BorderStroke(1.dp, colors.xpSoftBorder),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                  horizontalArrangement = Arrangement.spacedBy(3.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  GitGoodIcon(
                    icon = GitGoodIconType.SPARKLE,
                    contentDescription = null,
                    tint = colors.xpHi,
                    size = 11.dp,
                  )
                  Text(
                    text = "Slot",
                    style = typography.monoLabelSm,
                    color = colors.xpHi,
                  )
                }
              }
            }
          }
          Text(
            text = "${item.exerciseCount} exercises · ~${item.estimatedDurationMinutes} min",
            style = typography.monoLabelSm,
            color = colors.inkSecondary,
          )
        }
        if (trailingContent != null) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = trailingContent,
          )
        }
      }

      if (item.muscleSetCounts.isNotEmpty()) {
        MuscleSetChips(
          counts = item.muscleSetCounts,
          tagPrefix = "${tagPrefix}_chip",
        )
      }
    }
    footerContent?.invoke(this)
  }
}

/** Compact monospace status pill badge with optional leading glyph and marquee support. */
@Composable
fun StatusPillBadge(
  label: String,
  containerColor: Color,
  borderColor: Color,
  textColor: Color,
  leadingPrefix: String? = null,
  maxWidth: Dp? = null,
  enableMarquee: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val typography = GitGoodTheme.typography
  val sizeMod = if (maxWidth != null) Modifier.widthIn(max = maxWidth) else Modifier
  val textMod = if (enableMarquee) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier

  Surface(
    shape = RoundedCornerShape(GitGoodRadii.xs),
    color = containerColor,
    border = BorderStroke(1.dp, borderColor),
    modifier = modifier.then(sizeMod),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(3.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (leadingPrefix != null) {
        Text(
          text = leadingPrefix,
          style = typography.monoLabelSm,
          color = textColor,
          maxLines = 1,
          softWrap = false,
        )
      }
      Text(
        text = label,
        style = typography.monoLabelSm,
        color = textColor,
        maxLines = 1,
        softWrap = false,
        modifier = textMod,
      )
    }
  }
}

/** Compact `36.dp` icon button without Material minimum touch-target inflation. */
@Composable
fun CompactIconActionButton(
  icon: GitGoodIconType,
  contentDescription: String,
  onClick: () -> Unit,
  tag: String,
  enabled: Boolean = true,
  tint: Color = GitGoodTheme.colors.inkSecondary,
  containerColor: Color = Color.Transparent,
  borderColor: Color? = null,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Surface(
      onClick = onClick,
      enabled = enabled,
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = containerColor,
      border = borderColor?.let { BorderStroke(1.dp, it) },
      modifier = modifier
        .size(36.dp)
        .testTag(tag),
    ) {
      Box(contentAlignment = Alignment.Center) {
        GitGoodIcon(
          icon = icon,
          contentDescription = contentDescription,
          tint = if (enabled) tint else colors.inkMuted,
          size = 18.dp,
        )
      }
    }
  }
}
