package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Primary Obsidian Forge card container (`surface.card` + `1dp` border, rounded `14–20dp`).
 * Supports optional accent borders, elevation overrides, and click handling.
 */
@Composable
fun ObsidianCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  containerColor: Color = GitGoodTheme.colors.card,
  borderColor: Color = GitGoodTheme.colors.border,
  borderWidth: Dp = 1.dp,
  cornerRadius: Dp = GitGoodRadii.md,
  contentPadding: PaddingValues = PaddingValues(14.dp),
  shadowElevation: Dp = 0.dp,
  content: @Composable ColumnScope.() -> Unit,
) {
  val shape = RoundedCornerShape(cornerRadius)
  val border = BorderStroke(borderWidth, borderColor)
  val inkPrimary = GitGoodTheme.colors.inkPrimary

  if (onClick != null) {
    Surface(
      onClick = onClick,
      modifier = modifier,
      shape = shape,
      color = containerColor,
      contentColor = inkPrimary,
      border = border,
      shadowElevation = shadowElevation,
    ) {
      Column(
        modifier = Modifier.padding(contentPadding),
        content = content,
      )
    }
  } else {
    Surface(
      modifier = modifier,
      shape = shape,
      color = containerColor,
      contentColor = inkPrimary,
      border = border,
      shadowElevation = shadowElevation,
    ) {
      Column(
        modifier = Modifier.padding(contentPadding),
        content = content,
      )
    }
  }
}
