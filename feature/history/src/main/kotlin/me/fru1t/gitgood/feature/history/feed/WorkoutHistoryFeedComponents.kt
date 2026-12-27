package me.fru1t.gitgood.feature.history.feed

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing

/** Reverse-chronological keyset-paginated feed of [CommitRowUi] cards. */
@Composable
internal fun HistoryFeedList(
  content: WorkoutHistoryContent,
  onEvent: (WorkoutHistoryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("history_feed_list"),
    contentPadding = PaddingValues(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    items(items = content.commits, key = { it.commitId }) { row ->
      CommitSummaryCard(
        row = row,
        pickerMode = content.pickerMode,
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
            CircularProgressIndicator(modifier = Modifier.testTag("history_loading_more"))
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

/** Single Commit summary row with mandatory `⋮` [RowOverflowFallbackMenu] parity. */
@Composable
internal fun CommitSummaryCard(
  row: CommitRowUi,
  pickerMode: Boolean,
  onEvent: (WorkoutHistoryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val overflowActions = remember(row.commitId, pickerMode) {
    if (pickerMode) {
      listOf(
        OverflowMenuAction(id = "select", label = "Select Workout"),
        OverflowMenuAction(id = "filter_date", label = "Filter to Date"),
      )
    } else {
      listOf(
        OverflowMenuAction(id = "view", label = "View Details"),
        OverflowMenuAction(id = "amend", label = "Amend Commit"),
        OverflowMenuAction(id = "filter_date", label = "Filter to Date"),
      )
    }
  }

  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("history_commit_row_${row.commitId}")
      .clickable { onEvent(WorkoutHistoryUiEvent.CommitClicked(row.commitId)) },
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${row.localDateLabel} · ${row.originSummary}",
            modifier = Modifier.testTag("history_commit_title_${row.commitId}"),
          )
          Text(
            text = buildString {
              val xpSign = if (row.totalXpAwarded >= 0) "+" else ""
              append("${row.completedSetsCount} sets · $xpSign${row.totalXpAwarded} XP")
              if (row.segmentCount > 1) append(" · ${row.segmentCount} segments")
              row.branchName?.let { append(" · $it") }
            },
          )
        }
        RowOverflowFallbackMenu(
          actions = overflowActions,
          onActionClick = { action ->
            when (action.id) {
              "select", "view" -> onEvent(WorkoutHistoryUiEvent.CommitClicked(row.commitId))
              "amend" -> onEvent(WorkoutHistoryUiEvent.AmendCommitClicked(row.commitId))
              "filter_date" -> onEvent(WorkoutHistoryUiEvent.FilterByDate(row.localDate))
            }
          },
          tagPrefix = "history_commit_${row.commitId}",
        )
      }

      val badges = buildList {
        if (row.prCount > 0) add("PR ×${row.prCount}")
        if (row.capacityHighCount > 0) add("Cap High ×${row.capacityHighCount}")
        if (row.hasPendingLootbox) add("Loot Chest Ready")
        row.sentiment?.let { add("Sentiment: ${it.name}") }
        row.recoveryModeTags.forEach { add("Recovery: ${it.name}") }
      }
      if (badges.isNotEmpty()) {
        Text(text = badges.joinToString(" · "))
      }
      if (row.muscleLabels.isNotEmpty()) {
        Text(text = "Muscles: ${row.muscleLabels.joinToString(", ")}")
      }
      Text(text = row.zoneLabel)
    }
  }
}
