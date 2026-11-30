package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
internal fun TodayHubBody(
  content: TodayHubContent,
  emptyMessage: String?,
  onEvent: (TodayHubUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("today_hub_list"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (emptyMessage != null) {
      item(key = "first_launch_banner") {
        Text(
          text = emptyMessage,
          modifier = Modifier.testTag("today_empty_banner"),
        )
      }
    }

    item(key = "primary_workout_action") {
      PrimaryWorkoutActionCard(
        action = content.primaryAction,
        onClick = { onEvent(TodayHubUiEvent.PrimaryWorkoutActionClicked) },
      )
    }

    val lootbox = content.pendingLootbox
    if (lootbox != null) {
      item(key = "pending_lootbox") {
        PendingLootboxBanner(
          banner = lootbox,
          onClick = { onEvent(TodayHubUiEvent.PendingLootboxClicked) },
        )
      }
    }

    val rolloverSeason = content.quarterlyRolloverSeasonId
    if (rolloverSeason != null) {
      item(key = "quarterly_rollover") {
        QuarterlyRolloverBanner(
          seasonId = rolloverSeason.value,
          onViewClick = { onEvent(TodayHubUiEvent.QuarterlyRolloverClicked) },
          onDismissClick = {
            onEvent(TodayHubUiEvent.DismissQuarterlyRollover(rolloverSeason))
          },
        )
      }
    }

    item(key = "active_branch") {
      ActiveBranchCard(
        branch = content.activeBranch,
        onCardClick = { onEvent(TodayHubUiEvent.ActiveBranchCardClicked) },
        onQuickLaunchClick = { templateId ->
          onEvent(TodayHubUiEvent.NextExpectedQuickLaunchClicked(templateId))
        },
      )
    }

    if (
      content.layoffReentryActive ||
      content.activeRecoveryWindows.isNotEmpty() ||
      content.pendingInjuryCheckin != null
    ) {
      item(key = "recovery_alerts") {
        RecoveryAlertsSection(
          layoffReentryActive = content.layoffReentryActive,
          activeWindows = content.activeRecoveryWindows,
          pendingInjuryCheckin = content.pendingInjuryCheckin,
          onManageRecovery = { onEvent(TodayHubUiEvent.ManageRecoveryClicked) },
          onInjuryCheckin = { windowId ->
            onEvent(TodayHubUiEvent.InjuryCheckinClicked(windowId))
          },
        )
      }
    }

    item(key = "character_summary") {
      CharacterSummaryCard(
        summary = content.characterSummary,
        onHeaderClick = { onEvent(TodayHubUiEvent.CharacterHeaderClicked) },
        onMuscleClick = { muscleId ->
          onEvent(TodayHubUiEvent.MuscleNodeClicked(muscleId))
        },
      )
    }

    item(key = "bodyweight_card") {
      BodyweightSummaryCard(
        card = content.bodyweightCard,
        onClick = { onEvent(TodayHubUiEvent.BodyweightCardClicked) },
      )
    }

    item(key = "pinned_charts") {
      PinnedChartsSection(
        charts = content.pinnedCharts,
        onEvent = onEvent,
      )
    }

    item(key = "contribution_graph") {
      ContributionGraphSection(
        days = content.contributionDays,
        hasArchivedRewinds = content.hasArchivedRewinds,
        onDayClick = { day -> onEvent(TodayHubUiEvent.ContributionDayClicked(day)) },
        onPastRewindsClick = { onEvent(TodayHubUiEvent.PastQuarterlyRewindsClicked) },
      )
    }

    item(key = "spoke_navigation") {
      SpokeNavigationSection(
        onSpokeClick = { route -> onEvent(TodayHubUiEvent.SpokeClicked(route)) },
      )
    }
  }
}

@Composable
private fun PrimaryWorkoutActionCard(
  action: PrimaryWorkoutActionUi,
  onClick: () -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_primary_action_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "Workout (${action.derivedState.name})",
        modifier = Modifier.testTag("today_primary_state_label"),
      )
      val subtitle = action.statusSubtitle
      if (subtitle != null) {
        Text(
          text = subtitle,
          modifier = Modifier.testTag("today_primary_subtitle"),
        )
      }
      val timer = action.timerReadout
      if (timer != null) {
        Text(
          text = timer,
          modifier = Modifier.testTag("today_primary_timer"),
        )
      }
      Button(
        onClick = onClick,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("today_primary_workout_button"),
      ) {
        Text(text = action.buttonLabel)
      }
    }
  }
}
