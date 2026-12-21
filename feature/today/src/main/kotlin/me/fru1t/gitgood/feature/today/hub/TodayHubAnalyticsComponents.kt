package me.fru1t.gitgood.feature.today.hub

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun SpokeNavigationSection(
  onSpokeClick: (NavRoute) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  val spokes = listOf(
    Triple("Branches & Templates", "today_spoke_branches", NavRoute.BranchesHub),
    Triple("Exercise Library", "today_spoke_library", NavRoute.ExerciseLibrary),
    Triple("Data Lab", "today_spoke_datalab", NavRoute.DataLabOverview),
    Triple("History", "today_spoke_history", NavRoute.WorkoutHistory()),
    Triple("Character", "today_spoke_character", NavRoute.CharacterSheet),
  )

  LazyRow(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_spoke_nav_section"),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    items(spokes, key = { it.second }) { (label, tag, route) ->
      Surface(
        onClick = { onSpokeClick(route) },
        shape = RoundedCornerShape(GitGoodRadii.full),
        color = colors.card,
        border = BorderStroke(1.dp, colors.borderStrong),
        modifier = Modifier.testTag(tag),
      ) {
        Text(
          text = label,
          style = typography.labelSm,
          color = colors.inkPrimary,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
      }
    }
  }
}

@Composable
internal fun ContributionGraphSection(
  days: List<ContributionDayUi>,
  hasArchivedRewinds: Boolean,
  onDayClick: (ContributionDayUi) -> Unit,
  onPastRewindsClick: () -> Unit,
  onSeasonClick: (String) -> Unit = { onPastRewindsClick() },
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var scrubbedDay by remember(days) { mutableStateOf<ContributionDayUi?>(null) }

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_contribution_section"),
    containerColor = colors.card,
    borderColor = colors.borderStrong,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(14.dp),
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = "Training Commits", style = typography.titleMd, color = colors.inkPrimary)
          TextButton(
            onClick = onPastRewindsClick,
            modifier = Modifier.testTag("today_past_rewinds_link"),
          ) {
            Text(
              text = if (hasArchivedRewinds) "Past Rewinds →" else "Season Rewinds →",
              style = typography.monoMicro,
              color = colors.xp,
            )
          }
        }

        if (days.isEmpty() || days.none { it.commitCount > 0 }) {
          Text(
            text = "No commits recorded yet.",
            style = typography.labelSm,
            color = colors.inkSecondary,
            modifier = Modifier.testTag("today_contribution_empty"),
          )
        }

        if (days.isNotEmpty()) {
          ContributionScrollableGrid(
            days = days,
            scrubbedDay = scrubbedDay,
            onScrubbedDayChange = { scrubbedDay = it },
            onDayClick = onDayClick,
            onSeasonClick = onSeasonClick,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          StatusLegendItem(label = "Commit", color = colors.commit)
          StatusLegendItem(label = "Deload", color = colors.deload)
          StatusLegendItem(label = "Injury", color = colors.injury)
          StatusLegendItem(label = "Vacation", color = colors.vacation)
          StatusLegendItem(label = "None", color = colors.commitEmpty)
        }
      }

      androidx.compose.animation.AnimatedVisibility(
        visible = scrubbedDay != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
          .align(Alignment.TopCenter)
          .zIndex(10f),
      ) {
        scrubbedDay?.let { activeDay ->
          ContributionTooltipCard(
            day = activeDay,
            onInspect = {
              scrubbedDay = null
              onDayClick(activeDay)
            },
            onDismiss = { scrubbedDay = null },
          )
        }
      }
    }
  }
}

@Composable
private fun StatusLegendItem(
  label: String,
  color: Color,
) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .size(8.dp)
        .clip(RoundedCornerShape(2.dp))
        .background(color),
    )
    Text(
      text = label,
      style = GitGoodTheme.typography.monoMicro,
      color = GitGoodTheme.colors.inkMuted,
    )
  }
}
