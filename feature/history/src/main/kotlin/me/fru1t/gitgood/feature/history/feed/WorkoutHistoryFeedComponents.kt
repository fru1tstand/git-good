package me.fru1t.gitgood.feature.history.feed

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.MuscleSetChips
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Reverse-chronological keyset-paginated feed of compact visual [CommitRowUi] cards. */
@Composable
internal fun HistoryFeedList(
  content: WorkoutHistoryContent,
  onEvent: (WorkoutHistoryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("history_feed_list"),
    contentPadding = PaddingValues(horizontal = GitGoodSpacing.screenHorizontal, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    items(items = content.commits, key = { it.commitId }) { row ->
      CommitSummaryCard(
        row = row,
        onEvent = onEvent,
      )
    }

    if (content.hasMore) {
      item(key = "load_more_footer") {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
          contentAlignment = Alignment.Center,
        ) {
          if (content.isLoadingMore) {
            CircularProgressIndicator(
              color = colors.xp,
              modifier = Modifier.testTag("history_loading_more"),
            )
          } else {
            OutlinedButton(
              onClick = { onEvent(WorkoutHistoryUiEvent.LoadMore) },
              modifier = Modifier.testTag("history_load_more_button"),
            ) {
              Text(text = "Load More")
            }
          }
        }
      }
    }
  }
}

/**
 * Compact Obsidian Forge feed row with title, date/rotation/sets subtitle, expressive XP focal
 * badge, and single-line working-set muscle chips with tilted diagonal `"PR"` corner stickers.
 *
 * Intentionally gesture-free (tap-only) and omits per-row `⋮` overflow menus (ADR-014 compatible).
 */
@Composable
internal fun CommitSummaryCard(
  row: CommitRowUi,
  onEvent: (WorkoutHistoryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  val xpFill = when {
    row.prCount > 0 -> colors.legendarySoftFill
    row.totalXpAwarded <= 0 -> colors.roughDaySurface
    else -> colors.commitSoftFill
  }
  val xpBorder = when {
    row.prCount > 0 -> colors.legendarySoftBorder
    row.totalXpAwarded <= 0 -> colors.borderStrong
    else -> colors.commitSoftBorder
  }
  val xpTextColor = when {
    row.prCount > 0 -> colors.legendaryHi
    row.totalXpAwarded <= 0 -> colors.roughDayInk
    else -> colors.commitHi
  }

  ObsidianCard(
    onClick = { onEvent(WorkoutHistoryUiEvent.CommitClicked(row.commitId)) },
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(12.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("history_commit_row_${row.commitId}"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier
            .weight(1f)
            .padding(end = 8.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = row.title,
            style = typography.titleMd,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("history_commit_title_${row.commitId}"),
          )
          Text(
            text = row.subtitleLine,
            style = typography.monoLabelSm,
            color = colors.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("history_commit_subtitle_${row.commitId}"),
          )
        }

        Column(
          horizontalAlignment = Alignment.End,
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = xpFill,
            border = BorderStroke(1.dp, xpBorder),
          ) {
            Text(
              text = row.xpLabel,
              style = typography.monoTitleMd,
              color = xpTextColor,
              maxLines = 1,
              softWrap = false,
              modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .testTag("history_commit_xp_${row.commitId}"),
            )
          }
          if (row.hasPendingLootbox) {
            Surface(
              shape = RoundedCornerShape(GitGoodRadii.xs),
              color = colors.legendarySoftFill,
              border = BorderStroke(1.dp, colors.legendarySoftBorder),
              modifier = Modifier.testTag("history_commit_loot_${row.commitId}"),
            ) {
              Text(
                text = "Loot Ready",
                style = typography.monoMicro,
                color = colors.legendaryHi,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
        }
      }

      if (row.muscleSetCounts.isNotEmpty()) {
        MuscleSetChips(
          counts = row.muscleSetCounts,
          prMuscles = row.prMuscles,
          tagPrefix = "history_commit_${row.commitId}_muscle",
        )
      }
    }
  }
}
