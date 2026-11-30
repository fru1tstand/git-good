package me.fru1t.gitgood.feature.character.sheet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu

@Composable
internal fun BodyweightSectionHeader(
  bodyweightEffLabel: String?,
  bodyweightEffSourceLabel: String?,
  todayCheckinLogged: Boolean,
  bodyweightError: String?,
  isEmpty: Boolean,
  onLogClick: () -> Unit,
  onRetryClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("character_bw_header"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(text = "Bodyweight Log")
          Text(
            text = if (bodyweightEffLabel != null) {
              "Effective BW: $bodyweightEffLabel (${bodyweightEffSourceLabel ?: "Latest"})"
            } else {
              "Effective BW: Not logged yet"
            },
            modifier = Modifier.testTag("character_bw_eff"),
          )
          Text(
            text = if (todayCheckinLogged) {
              "Today's +20 XP Check-In Logged"
            } else {
              "Today's +20 XP Check-In Available"
            },
          )
        }
        Button(
          onClick = onLogClick,
          modifier = Modifier.testTag("character_log_bodyweight_button"),
        ) {
          Text(text = "+ Log Weight")
        }
      }

      if (bodyweightError != null) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("character_bw_error"),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = bodyweightError, modifier = Modifier.weight(1f))
          TextButton(
            onClick = onRetryClick,
            modifier = Modifier.testTag("character_bw_retry"),
          ) {
            Text(text = "Retry")
          }
        }
      } else if (isEmpty) {
        Text(
          text = "No bodyweight entries yet.",
          modifier = Modifier.testTag("character_bw_empty"),
        )
      }
    }
  }
}

@Composable
internal fun BodyweightRowItem(
  row: BodyweightRowUi,
  onEditClick: () -> Unit,
  onDeleteRequest: () -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("character_bw_row_${row.id}")
      .clickable(onClick = onEditClick),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(text = row.valueLabel)
        Text(text = row.dateLabel)
      }
      RowOverflowFallbackMenu(
        actions = listOf(
          OverflowMenuAction(id = "edit", label = "Edit"),
          OverflowMenuAction(id = "delete", label = "Delete", isDestructive = true),
        ),
        onActionClick = { action ->
          when (action.id) {
            "edit" -> onEditClick()
            "delete" -> onDeleteRequest()
          }
        },
        tagPrefix = "character_bw_${row.id}",
      )
    }
  }
}

@Composable
internal fun LoadMoreFooterButton(
  tag: String,
  isLoading: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedButton(
    onClick = onClick,
    enabled = !isLoading,
    modifier = modifier
      .fillMaxWidth()
      .testTag(tag),
  ) {
    Text(text = if (isLoading) "Loading..." else "Load More (50/page)")
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AchievementsHeader(
  selectedFilter: AchievementFilter,
  isEmpty: Boolean,
  onFilterSelect: (AchievementFilter) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("character_achievements_header"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(text = "Achievements")
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      AchievementFilter.entries.forEach { filter ->
        FilterChip(
          selected = selectedFilter == filter,
          onClick = { onFilterSelect(filter) },
          label = { Text(text = filter.label) },
          modifier = Modifier.testTag("character_ach_filter_${filter.name}"),
        )
      }
    }
    if (isEmpty) {
      Text(
        text = "No achievements match this filter.",
        modifier = Modifier.testTag("character_ach_empty"),
      )
    }
  }
}

@Composable
internal fun AchievementRowItem(
  row: AchievementRowUi,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("character_ach_row_${row.id.name}"),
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
      ) {
        Text(text = row.title)
        val badge = if (row.isUnlocked) {
          "Unlocked ×${row.completionCount} (+${row.xpReward} XP)"
        } else {
          "Locked (+${row.xpReward} XP)"
        }
        Text(text = badge)
      }
      Text(
        text = row.description,
        modifier = Modifier.testTag("character_ach_desc_${row.id.name}"),
      )
      Text(
        text = row.progressLabel,
        modifier = Modifier.testTag("character_ach_progress_${row.id.name}"),
      )
      LinearProgressIndicator(
        progress = { row.progressFraction },
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}
