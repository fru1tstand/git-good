package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Canonical Obsidian Forge screen top header featuring a `44.dp` bordered back button,
 * single-line ellipsized title + optional subtitle, trailing action slot, and bottom divider.
 */
@Composable
fun GitGoodTopHeader(
  title: String,
  modifier: Modifier = Modifier,
  onBackClick: (() -> Unit)? = null,
  backIcon: GitGoodIconType = GitGoodIconType.ARROW_BACK,
  backContentDescription: String = "Back",
  backButtonTestTag: String? = null,
  titleTestTag: String? = null,
  subtitle: String? = null,
  subtitleTestTag: String? = null,
  showDivider: Boolean = true,
  onTitleClick: (() -> Unit)? = null,
  actions: @Composable RowScope.() -> Unit = {},
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
      ) {
        if (onBackClick != null) {
          Surface(
            onClick = onBackClick,
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = colors.card,
            border = BorderStroke(1.dp, colors.borderStrong),
            modifier = Modifier
              .size(44.dp)
              .then(if (backButtonTestTag != null) Modifier.testTag(backButtonTestTag) else Modifier),
          ) {
            Box(contentAlignment = Alignment.Center) {
              GitGoodIcon(
                icon = backIcon,
                contentDescription = backContentDescription,
                tint = colors.inkPrimary,
                size = 20.dp,
              )
            }
          }
        }
        Column(
          verticalArrangement = Arrangement.spacedBy(2.dp),
          modifier = Modifier.weight(1f, fill = false),
        ) {
          Text(
            text = title,
            style = typography.titleLg,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
              .then(
                if (onTitleClick != null) {
                  Modifier
                    .clip(RoundedCornerShape(GitGoodRadii.xs))
                    .clickable(role = Role.Button, onClick = onTitleClick)
                } else {
                  Modifier
                },
              )
              .then(if (titleTestTag != null) Modifier.testTag(titleTestTag) else Modifier),
          )
          if (subtitle != null) {
            Text(
              text = subtitle,
              style = typography.monoLabelSm,
              color = colors.inkSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = if (subtitleTestTag != null) Modifier.testTag(subtitleTestTag) else Modifier,
            )
          }
        }
      }
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = actions,
      )
    }
    if (showDivider) {
      HorizontalDivider(color = colors.border)
    }
  }
}
