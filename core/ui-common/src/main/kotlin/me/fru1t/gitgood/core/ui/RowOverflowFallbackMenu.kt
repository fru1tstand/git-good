package me.fru1t.gitgood.core.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Semantic color tone for an [OverflowMenuAction] label inside [RowOverflowFallbackMenu]. */
enum class OverflowMenuTone {
  DEFAULT,
  POSITIVE,
  DESTRUCTIVE,
}

/** Descriptor for an action exposed inside [RowOverflowFallbackMenu]. */
@Immutable
data class OverflowMenuAction(
  val id: String,
  val label: String,
  val enabled: Boolean = true,
  val isDestructive: Boolean = false,
  val tone: OverflowMenuTone = if (isDestructive) OverflowMenuTone.DESTRUCTIVE else OverflowMenuTone.DEFAULT,
)

/**
 * Mandatory `⋮` accessibility fallback menu (`ADR-014`) giving 1-tap parity for every
 * swipe or press-and-hold row gesture, styled in Obsidian Forge tokens.
 */
@Composable
fun RowOverflowFallbackMenu(
  actions: List<OverflowMenuAction>,
  onActionClick: (OverflowMenuAction) -> Unit,
  tagPrefix: String,
  modifier: Modifier = Modifier,
  triggerContentDescription: String = "More actions",
  compact: Boolean = false,
  compactHorizontalPadding: Dp = 8.dp,
  compactVerticalPadding: Dp = 6.dp,
  compactMinWidth: Dp = 28.dp,
  compactMinHeight: Dp = 36.dp,
  fillMaxHeightInCompact: Boolean = false,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var expanded by remember { mutableStateOf(false) }

  Box(modifier = modifier) {
    if (compact) {
      val baseViewConfig = LocalViewConfiguration.current
      val zeroTouchViewConfig = remember(baseViewConfig) {
        object : ViewConfiguration by baseViewConfig {
          override val minimumTouchTargetSize: DpSize = DpSize.Zero
        }
      }
      CompositionLocalProvider(
        LocalMinimumInteractiveComponentSize provides Dp.Unspecified,
        LocalViewConfiguration provides zeroTouchViewConfig,
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .then(if (fillMaxHeightInCompact) Modifier.fillMaxHeight() else Modifier)
            .defaultMinSize(minWidth = compactMinWidth, minHeight = compactMinHeight)
            .clip(RoundedCornerShape(GitGoodRadii.sm))
            .testTag("${tagPrefix}_overflow_trigger")
            .semantics { contentDescription = triggerContentDescription }
            .clickable { expanded = true }
            .padding(horizontal = compactHorizontalPadding, vertical = compactVerticalPadding),
        ) {
          Text(text = "⋮", style = typography.titleMd, color = colors.inkSecondary)
        }
      }
    } else {
      TextButton(
        onClick = { expanded = true },
        colors = ButtonDefaults.textButtonColors(contentColor = colors.inkSecondary),
        modifier = Modifier
          .testTag("${tagPrefix}_overflow_trigger")
          .semantics { contentDescription = triggerContentDescription },
      ) {
        Text(text = "⋮", style = typography.titleMd)
      }
    }
    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      containerColor = colors.elevated,
    ) {
      actions.forEach { action ->
        val labelColor = when {
          !action.enabled -> colors.inkMuted
          action.tone == OverflowMenuTone.DESTRUCTIVE -> colors.destructive
          action.tone == OverflowMenuTone.POSITIVE -> colors.commitHi
          else -> colors.inkPrimary
        }
        DropdownMenuItem(
          text = {
            Text(
              text = action.label,
              style = typography.bodyMd,
              color = labelColor,
            )
          },
          enabled = action.enabled,
          onClick = {
            expanded = false
            onActionClick(action)
          },
          modifier = Modifier.testTag("${tagPrefix}_overflow_${action.id}"),
        )
      }
    }
  }
}
