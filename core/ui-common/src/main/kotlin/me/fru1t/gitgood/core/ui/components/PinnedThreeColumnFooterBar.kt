package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Floating Obsidian Forge 3-column pill footer shared by Active Workout and Manual Workout
 * Builder, with optional trailing CTA slot (e.g., `DONE!`).
 *
 * @param matchTrailingHeight Attaches `Modifier.height(IntrinsicSize.Min)` to the outer row so
 *   trailing CTAs using `Modifier.fillMaxHeight()` stay bounded to the pill height. Callers whose
 *   `trailingContent` uses `fillMaxHeight()` inside `AnimatedVisibility` MUST pass `true`
 *   unconditionally rather than binding it to visibility state, otherwise exit frames measure
 *   without `IntrinsicSize.Min` and expand `fillMaxHeight()` to full screen height.
 */
@Composable
fun PinnedThreeColumnFooterBar(
  onBarClick: () -> Unit,
  leftColumn: @Composable ColumnScope.() -> Unit,
  middleColumn: @Composable ColumnScope.() -> Unit,
  rightColumn: @Composable ColumnScope.() -> Unit,
  modifier: Modifier = Modifier,
  barModifier: Modifier = Modifier,
  borderColor: Color = GitGoodTheme.colors.borderStrong,
  matchTrailingHeight: Boolean = false,
  trailingContent: (@Composable RowScope.() -> Unit)? = null,
) {
  val colors = GitGoodTheme.colors

  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 10.dp)
      .then(if (matchTrailingHeight) Modifier.height(IntrinsicSize.Min) else Modifier),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Surface(
      shape = RoundedCornerShape(GitGoodRadii.lg),
      color = colors.elevated,
      contentColor = colors.inkPrimary,
      border = BorderStroke(1.dp, borderColor),
      shadowElevation = 12.dp,
      modifier = Modifier
        .weight(1f)
        .heightIn(min = 54.dp)
        .then(barModifier)
        .clickable(onClick = onBarClick),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(2.dp),
          content = leftColumn,
        )

        FooterColumnDivider()

        Column(
          modifier = Modifier.weight(1f),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(2.dp),
          content = middleColumn,
        )

        FooterColumnDivider()

        Column(
          modifier = Modifier.weight(1f),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(2.dp),
          content = rightColumn,
        )
      }
    }

    trailingContent?.invoke(this)
  }
}

@Composable
private fun FooterColumnDivider() {
  Box(
    modifier = Modifier
      .padding(horizontal = 4.dp)
      .width(1.dp)
      .height(26.dp)
      .background(GitGoodTheme.colors.border),
  )
}
