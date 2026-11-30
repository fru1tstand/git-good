package me.fru1t.gitgood.feature.character.rewind

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.ui.StateHost

@Composable
fun QuarterlyRewindRoute(
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: QuarterlyRewindViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        QuarterlyRewindUiEffect.NavigateBack -> onClose()
      }
    }
  }

  QuarterlyRewindContentView(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuarterlyRewindContentView(
  state: QuarterlyRewindUiState,
  onEvent: (QuarterlyRewindUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("quarterly_rewind_root"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Quarterly Rewind",
        modifier = Modifier.testTag("rewind_title"),
      )
      TextButton(
        onClick = { onEvent(QuarterlyRewindUiEvent.CloseClicked) },
        modifier = Modifier.testTag("rewind_close_button"),
      ) {
        Text(text = "Close")
      }
    }
    HorizontalDivider()

    if (state.availableSeasons.isNotEmpty()) {
      FlowRow(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 8.dp)
          .testTag("rewind_season_switcher"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        state.availableSeasons.forEach { seasonId ->
          FilterChip(
            selected = state.selectedSeason == seasonId,
            onClick = { onEvent(QuarterlyRewindUiEvent.SeasonSelected(seasonId)) },
            label = { Text(text = seasonId.value) },
            modifier = Modifier.testTag("rewind_season_${seasonId.value}"),
          )
        }
      }
    }

    StateHost(
      state = state.loadState,
      onRetry = { onEvent(QuarterlyRewindUiEvent.RetryObserve) },
      modifier = Modifier.fillMaxSize(),
    ) { content ->
      RewindSnapshotBody(content = content)
    }
  }
}

@Composable
private fun RewindSnapshotBody(
  content: QuarterlyRewindContent,
) {
  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("rewind_content_list"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item(key = "header") {
      OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("rewind_header_card")) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(text = "Season ${content.seasonId.value}")
          Text(text = content.dateRangeLabel)
          Text(
            text = "Final Seasonal Athlete Lv. ${content.finalSeasonalAthleteLevel} (${content.totalSeasonalXp} XP)",
            modifier = Modifier.testTag("rewind_athlete_level"),
          )
        }
      }
    }

    item(key = "aggregates") {
      OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("rewind_aggregates_card")) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(text = "Season Totals")
          Text(text = "Commits: ${content.totalCommits} | Working Sets: ${content.totalWorkingSets}")
          Text(
            text = "Effective Tonnage: ${content.tonnageLabel}",
            modifier = Modifier.testTag("rewind_tonnage"),
          )
          Text(
            text = "Cardio Distance: ${content.cardioDistanceLabel}",
            modifier = Modifier.testTag("rewind_cardio"),
          )
          Text(
            text = "Longest Streak: ${content.longestStreakLabel} | Cycles Completed: ${content.completedBranchCyclesCount}",
          )
        }
      }
    }

    item(key = "muscles") {
      OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("rewind_muscles_card")) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(text = "Final Seasonal Muscle Levels")
          content.muscleLevels.forEach { muscle ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("rewind_muscle_${muscle.muscleId.name}"),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(text = muscle.label)
              Text(text = "Lv. ${muscle.finalSeasonalLevel}")
            }
          }
        }
      }
    }

    item(key = "highlights") {
      OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("rewind_highlights_card")) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(text = "Highlights")
          Text(
            text = if (content.topPrs.isEmpty()) {
              "Top PRs: None recorded"
            } else {
              "Top PRs: ${content.topPrs.joinToString(", ")}"
            },
          )
          Text(
            text = if (content.capacityHighLabels.isEmpty()) {
              "Capacity Highs: None recorded"
            } else {
              "Capacity Highs: ${content.capacityHighLabels.joinToString(", ")}"
            },
          )
          if (content.nonagonShareItems.isNotEmpty()) {
            Text(
              text = "Nonagon Snapshot: " +
                content.nonagonShareItems.joinToString(", ") { "${it.label} ${it.percentLabel}" },
            )
          }
          if (content.subRegionShareItems.isNotEmpty()) {
            Text(
              text = "Sub-Region Snapshot: " +
                content.subRegionShareItems.joinToString(", ") { "${it.label} ${it.percentLabel}" },
            )
          }
          Text(
            text = if (content.unlockedAchievementTitles.isEmpty()) {
              "Achievements Unlocked: None"
            } else {
              "Achievements Unlocked: ${content.unlockedAchievementTitles.joinToString(", ")}"
            },
          )
        }
      }
    }
  }
}
