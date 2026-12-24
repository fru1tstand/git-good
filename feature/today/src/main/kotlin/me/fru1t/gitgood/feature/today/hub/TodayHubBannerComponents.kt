package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.layoffStripes
import me.fru1t.gitgood.core.ui.components.recoveryStripes
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun PendingLootboxBanner(
  banner: PendingLootboxBannerUi,
  onClick: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    onClick = onClick,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_pending_lootbox_banner"),
    containerColor = colors.legendarySoftFill,
    borderColor = colors.legendarySoftBorder,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(16.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = "✦ ${banner.label}",
          style = typography.titleMd.copy(fontWeight = FontWeight.Bold),
          color = colors.legendaryHi,
        )
        Text(
          text = "Tap to open XP Loot Chest",
          style = typography.bodyMd,
          color = colors.inkSecondary,
        )
      }
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .heightIn(min = 44.dp)
          .clip(RoundedCornerShape(GitGoodRadii.sm))
          .background(colors.legendary)
          .padding(horizontal = 14.dp, vertical = 10.dp),
      ) {
        Text(
          text = "Open →",
          style = typography.bodyMd.copy(fontWeight = FontWeight.Bold),
          color = colors.inkInverse,
        )
      }
    }
  }
}

@Composable
internal fun QuarterlyRolloverBanner(
  seasonId: String,
  onViewClick: () -> Unit,
  onDismissClick: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_quarterly_rollover_banner"),
    containerColor = colors.xpSoftFill,
    borderColor = colors.xpSoftBorder,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(16.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(
        text = "Season $seasonId Quarterly Rewind Ready",
        style = typography.titleMd.copy(fontWeight = FontWeight.Bold),
        color = colors.xpHi,
      )
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Button(
          onClick = onViewClick,
          colors = ButtonDefaults.buttonColors(
            containerColor = colors.xp,
            contentColor = colors.inkInverse,
          ),
          shape = RoundedCornerShape(GitGoodRadii.sm),
          modifier = Modifier
            .heightIn(min = 44.dp)
            .testTag("today_rollover_view_button"),
        ) {
          Text(
            text = "View Rewind",
            style = typography.bodyMd.copy(fontWeight = FontWeight.Bold),
          )
        }
        TextButton(
          onClick = onDismissClick,
          modifier = Modifier
            .heightIn(min = 44.dp)
            .testTag("today_rollover_dismiss_button"),
        ) {
          Text(text = "Dismiss", style = typography.bodyMd, color = colors.inkSecondary)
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
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_recovery_section"),
    containerColor = colors.card,
    borderColor = colors.borderStrong,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 44.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "RECOVERY & STATUS",
          style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
          color = colors.xp,
        )
        Box(
          contentAlignment = Alignment.CenterEnd,
          modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(GitGoodRadii.sm))
            .clickable(role = Role.Button, onClick = onManageRecovery)
            .padding(horizontal = 8.dp)
            .testTag("today_manage_recovery_button"),
        ) {
          Text(
            text = "Manage",
            style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
            color = colors.xpHi,
          )
        }
      }

      if (layoffReentryActive) {
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("today_layoff_reentry_banner"),
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = Color.Transparent,
          border = BorderStroke(1.dp, colors.layoff.copy(alpha = 0.40f)),
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(GitGoodRadii.sm))
              .layoffStripes(colors)
              .padding(horizontal = 14.dp, vertical = 10.dp),
          ) {
            Text(
              text = "Layoff Re-Entry Active (≥42d idle)",
              style = typography.monoBodyMd,
              color = colors.inkPrimary,
            )
          }
        }
      }

      if (pendingInjuryCheckin != null) {
        val checkinShape = RoundedCornerShape(GitGoodRadii.sm)
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("today_injury_checkin_banner")
            .clickable(role = Role.Button) { onInjuryCheckin(pendingInjuryCheckin.windowId) },
          shape = checkinShape,
          color = Color.Transparent,
          border = BorderStroke(1.dp, colors.softBorder(colors.injury, 0.50f)),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(checkinShape)
              .recoveryStripes(RecoveryWindowType.INJURY, colors)
              .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = pendingInjuryCheckin.summary,
              style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
              color = colors.legendaryHi,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = "Check in →",
              style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
              color = colors.legendaryHi,
            )
          }
        }
      }

      activeWindows.forEach { window ->
        val accent = when (window.type) {
          RecoveryWindowType.DELOAD -> colors.deload
          RecoveryWindowType.INJURY -> colors.injury
          RecoveryWindowType.VACATION -> colors.vacation
        }
        val windowShape = RoundedCornerShape(GitGoodRadii.sm)
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("today_recovery_window_${window.windowId}"),
          shape = windowShape,
          color = Color.Transparent,
          border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .clip(windowShape)
              .recoveryStripes(window.type, colors)
              .padding(horizontal = 14.dp, vertical = 10.dp),
          ) {
            Text(
              text = window.summary,
              style = typography.monoBodyMd,
              color = accent,
            )
          }
        }
      }
    }
  }
}
