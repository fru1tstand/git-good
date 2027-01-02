package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.nav.LibraryTab
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.components.FadingHorizontalChipRow
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

// INCOMPLETE: Top spoke pills are slated for removal in a broader navigation rework; intentionally left unpolished.
@Composable
internal fun SpokeNavigationSection(
  onSpokeClick: (NavRoute) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val pillShape = RoundedCornerShape(GitGoodRadii.full)

  val spokes = listOf(
    Triple("Library", "today_spoke_library", NavRoute.Library(LibraryTab.ROTATIONS)),
    Triple("Data Lab", "today_spoke_datalab", NavRoute.DataLabOverview),
    Triple("Character", "today_spoke_character", NavRoute.CharacterSheet),
  )

  FadingHorizontalChipRow(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 2.dp)
      .testTag("today_spoke_nav_section"),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    items(spokes, key = { it.second }) { (label, tag, route) ->
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .heightIn(min = 44.dp)
          .clip(pillShape)
          .background(colors.card)
          .border(1.dp, colors.borderStrong, pillShape)
          .clickable(role = Role.Button) { onSpokeClick(route) }
          .padding(horizontal = 16.dp, vertical = 10.dp)
          .testTag(tag),
      ) {
        Text(
          text = label,
          style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
          color = colors.inkPrimary,
          maxLines = 1,
        )
      }
    }
  }
}
