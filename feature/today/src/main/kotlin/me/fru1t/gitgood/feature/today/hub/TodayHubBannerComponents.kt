package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
internal fun PendingLootboxBanner(
  banner: PendingLootboxBannerUi,
  onClick: () -> Unit,
) {
  OutlinedCard(
    onClick = onClick,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_pending_lootbox_banner"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(text = banner.label)
        Text(text = "Tap to open Loot Chest")
      }
      Text(text = "Open")
    }
  }
}

@Composable
internal fun QuarterlyRolloverBanner(
  seasonId: String,
  onViewClick: () -> Unit,
  onDismissClick: () -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_quarterly_rollover_banner"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(text = "Season $seasonId Quarterly Rewind Ready")
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onViewClick,
          modifier = Modifier.testTag("today_rollover_view_button"),
        ) {
          Text(text = "View Rewind")
        }
        TextButton(
          onClick = onDismissClick,
          modifier = Modifier.testTag("today_rollover_dismiss_button"),
        ) {
          Text(text = "Dismiss")
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActiveBranchCard(
  branch: ActiveBranchCardUi?,
  onCardClick: () -> Unit,
  onQuickLaunchClick: (String) -> Unit,
) {
  OutlinedCard(
    onClick = onCardClick,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_active_branch_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (branch == null) {
        Text(
          text = "No active Branch",
          modifier = Modifier.testTag("today_no_active_branch"),
        )
        Text(text = "Tap to create or activate a training Branch")
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = branch.name,
            modifier = Modifier.testTag("today_branch_name"),
          )
          Text(text = "${branch.completedCount}/${branch.totalCount}")
        }
        Text(
          text = if (branch.sequenceIntact) "Cycle sequence intact" else "Cycle out of order",
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          branch.templates.forEach { item ->
            Text(text = "${item.name} [${item.status.name}]")
          }
        }
        val nextId = branch.nextExpectedTemplateId
        val nextName = branch.nextExpectedTemplateName
        if (nextId != null && nextName != null) {
          OutlinedButton(
            onClick = { onQuickLaunchClick(nextId) },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("today_branch_next_expected_button"),
          ) {
            Text(text = "Next Expected: $nextName")
          }
        }
      }
    }
  }
}

@Composable
internal fun RecoveryAlertsSection(
  layoffReentryActive: Boolean,
  activeWindows: List<RecoveryBannerItemUi>,
  pendingInjuryCheckin: InjuryCheckinBannerUi?,
  onManageRecovery: () -> Unit,
  onInjuryCheckin: (String) -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_recovery_section"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (layoffReentryActive) {
        Text(
          text = "Layoff Re-Entry Active (≥42d idle)",
          modifier = Modifier.testTag("today_layoff_reentry_banner"),
        )
      }
      if (pendingInjuryCheckin != null) {
        OutlinedCard(
          onClick = { onInjuryCheckin(pendingInjuryCheckin.windowId) },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("today_injury_checkin_banner"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = pendingInjuryCheckin.summary,
              modifier = Modifier.weight(1f),
            )
            Text(text = "Check in")
          }
        }
      }
      activeWindows.forEach { window ->
        Text(
          text = window.summary,
          modifier = Modifier.testTag("today_recovery_window_${window.windowId}"),
        )
      }
      TextButton(
        onClick = onManageRecovery,
        modifier = Modifier.testTag("today_manage_recovery_button"),
      ) {
        Text(text = "Manage Recovery")
      }
    }
  }
}
