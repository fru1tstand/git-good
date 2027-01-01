package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** 3-tier Obsidian Forge button sizing scale (`DESIGN_TOKENS.md` §6). */
enum class ObsidianButtonSize(
  val minHeight: Dp,
  val cornerRadius: Dp,
  val contentPadding: PaddingValues,
  val iconSize: Dp,
) {
  /** 48dp full-width hero/primary card CTAs (`16sp SemiBold`, `typography.titleMd`). */
  FULL(
    minHeight = 48.dp,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    iconSize = 18.dp,
  ),

  /** 44dp standard in-card action buttons, full-width or 2-up (`14sp SemiBold`). */
  CARD(
    minHeight = 44.dp,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
    iconSize = 16.dp,
  ),

  /** 36dp compact inline pills/actions (`12sp SemiBold`, `typography.labelSm`). */
  COMPACT(
    minHeight = 36.dp,
    cornerRadius = GitGoodRadii.sm,
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    iconSize = 14.dp,
  ),
}

/** Enabled and disabled container/content/border colors for [ObsidianActionButton]. */
@Immutable
data class ObsidianButtonColors(
  val containerColor: Color,
  val contentColor: Color,
  val borderColor: Color,
  val disabledContainerColor: Color,
  val disabledContentColor: Color,
  val disabledBorderColor: Color,
)

/** Preset Obsidian Forge color schemes for [ObsidianActionButton]. */
object ObsidianActionButtonDefaults {
  @Composable
  fun secondary(
    containerColor: Color = GitGoodTheme.colors.interactive,
    contentColor: Color = GitGoodTheme.colors.inkPrimary,
    borderColor: Color = GitGoodTheme.colors.borderStrong,
    disabledContainerColor: Color = GitGoodTheme.colors.completed,
    disabledContentColor: Color = GitGoodTheme.colors.inkMuted,
    disabledBorderColor: Color = GitGoodTheme.colors.border,
  ): ObsidianButtonColors = ObsidianButtonColors(
    containerColor = containerColor,
    contentColor = contentColor,
    borderColor = borderColor,
    disabledContainerColor = disabledContainerColor,
    disabledContentColor = disabledContentColor,
    disabledBorderColor = disabledBorderColor,
  )

  @Composable
  fun primary(
    containerColor: Color = GitGoodTheme.colors.commit,
    contentColor: Color = GitGoodTheme.colors.inkInverse,
    borderColor: Color = containerColor,
    disabledContainerColor: Color = GitGoodTheme.colors.interactive,
    disabledContentColor: Color = GitGoodTheme.colors.inkMuted,
    disabledBorderColor: Color = GitGoodTheme.colors.border,
  ): ObsidianButtonColors = ObsidianButtonColors(
    containerColor = containerColor,
    contentColor = contentColor,
    borderColor = borderColor,
    disabledContainerColor = disabledContainerColor,
    disabledContentColor = disabledContentColor,
    disabledBorderColor = disabledBorderColor,
  )

  @Composable
  fun softAccent(
    containerColor: Color = GitGoodTheme.colors.xpSoftFill,
    contentColor: Color = GitGoodTheme.colors.xpHi,
    borderColor: Color = GitGoodTheme.colors.xpSoftBorder,
    disabledContainerColor: Color = GitGoodTheme.colors.completed,
    disabledContentColor: Color = GitGoodTheme.colors.inkMuted,
    disabledBorderColor: Color = GitGoodTheme.colors.border,
  ): ObsidianButtonColors = ObsidianButtonColors(
    containerColor = containerColor,
    contentColor = contentColor,
    borderColor = borderColor,
    disabledContainerColor = disabledContainerColor,
    disabledContentColor = disabledContentColor,
    disabledBorderColor = disabledBorderColor,
  )

  @Composable
  fun destructiveSoft(
    containerColor: Color = GitGoodTheme.colors.destructiveSoftFill,
    contentColor: Color = GitGoodTheme.colors.destructive,
    borderColor: Color = GitGoodTheme.colors.destructiveSoftBorder,
    disabledContainerColor: Color = GitGoodTheme.colors.completed,
    disabledContentColor: Color = GitGoodTheme.colors.inkMuted,
    disabledBorderColor: Color = GitGoodTheme.colors.border,
  ): ObsidianButtonColors = ObsidianButtonColors(
    containerColor = containerColor,
    contentColor = contentColor,
    borderColor = borderColor,
    disabledContainerColor = disabledContainerColor,
    disabledContentColor = disabledContentColor,
    disabledBorderColor = disabledBorderColor,
  )
}

/**
 * Shared 3-tier Obsidian Forge action button enforcing crisp typography (`16sp` / `14sp` / `12sp`),
 * single-line ellipsis protection, and exact height fidelity without Material 48dp touch inflation.
 */
@Composable
fun ObsidianActionButton(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  size: ObsidianButtonSize = ObsidianButtonSize.CARD,
  colors: ObsidianButtonColors = ObsidianActionButtonDefaults.secondary(),
  cornerRadius: Dp = size.cornerRadius,
  contentPadding: PaddingValues = size.contentPadding,
  leadingIcon: GitGoodIconType? = null,
  useMonospace: Boolean = false,
) {
  val typography = GitGoodTheme.typography
  val textStyle = when (size) {
    ObsidianButtonSize.FULL -> if (useMonospace) typography.monoTitleMd else typography.titleMd
    ObsidianButtonSize.CARD -> if (useMonospace) {
      typography.monoBodyMd.copy(fontWeight = FontWeight.SemiBold)
    } else {
      typography.bodyMd.copy(fontWeight = FontWeight.SemiBold)
    }

    ObsidianButtonSize.COMPACT -> if (useMonospace) typography.monoLabelSm else typography.labelSm
  }
  val resolvedContentColor = if (enabled) colors.contentColor else colors.disabledContentColor
  val resolvedContainerColor = if (enabled) colors.containerColor else colors.disabledContainerColor
  val resolvedBorderColor = if (enabled) colors.borderColor else colors.disabledBorderColor

  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Surface(
      onClick = onClick,
      enabled = enabled,
      shape = RoundedCornerShape(cornerRadius),
      color = resolvedContainerColor,
      contentColor = resolvedContentColor,
      border = BorderStroke(1.dp, resolvedBorderColor),
      modifier = modifier
        .defaultMinSize(minHeight = size.minHeight)
        .semantics { role = Role.Button },
    ) {
      Row(
        modifier = Modifier.padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (leadingIcon != null) {
          GitGoodIcon(
            icon = leadingIcon,
            contentDescription = null,
            tint = resolvedContentColor,
            size = size.iconSize,
          )
        }
        Text(
          text = label,
          style = textStyle,
          color = resolvedContentColor,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
