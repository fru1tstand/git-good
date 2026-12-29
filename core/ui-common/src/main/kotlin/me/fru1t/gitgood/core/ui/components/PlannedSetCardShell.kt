package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Shared Obsidian Forge set-row card shell with optional `3.dp` superset accent left rail.
 */
@Composable
fun PlannedSetCardShell(
  modifier: Modifier = Modifier,
  isSupersetGroup: Boolean = false,
  supersetAccent: Color? = null,
  containerColor: Color? = null,
  borderColor: Color? = null,
  contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = GitGoodTheme.colors
  val resolvedAccent = supersetAccent ?: colors.supersetColor(0)
  val resolvedContainer = containerColor
    ?: if (isSupersetGroup) colors.softFill(resolvedAccent, alpha = 0.06f).compositeOver(colors.card) else colors.card
  val resolvedBorder = borderColor ?: colors.border

  Surface(
    shape = RoundedCornerShape(GitGoodRadii.md),
    color = resolvedContainer,
    contentColor = colors.inkPrimary,
    border = BorderStroke(1.dp, resolvedBorder),
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(IntrinsicSize.Min),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (isSupersetGroup) {
        Box(
          modifier = Modifier
            .width(3.dp)
            .fillMaxHeight()
            .background(resolvedAccent),
        )
      }
      Column(
        modifier = Modifier
          .weight(1f)
          .padding(contentPadding),
        content = content,
      )
    }
  }
}
