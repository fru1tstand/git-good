package me.fru1t.gitgood.feature.today.stale

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun FastForwardResolutionActions(
  content: StaleDraftContent,
  onEvent: (StaleDraftUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val originRef = content.originShortLabel.ifBlank { "origin date" }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      text = "CHOOSE RESOLUTION",
      style = typography.monoLabelSm,
      color = colors.inkMuted,
    )

    if (content.showCommitLoggedOnly) {
      ResolutionActionCard(
        badge = "drop",
        title = if (content.isResolving) "Finishing into Debrief…" else "Start a new workout",
        subtitle = "Commit ${content.loggedSetsCount} sets to $originRef & drop ${content.unloggedSetsCount} unfinished → Debrief",
        isPrimary = true,
        enabled = !content.isResolving,
        tag = "stale_action_commit_only",
        onClick = { onEvent(StaleDraftUiEvent.CommitLoggedOnlyClicked) },
      )
    }

    if (content.showCommitAndCopyRemaining) {
      ResolutionActionCard(
        badge = "stash",
        title = "Save for next workout",
        subtitle = "Commit ${content.loggedSetsCount} sets to $originRef · Stage ${content.unloggedSetsCount} unfinished for today",
        isPrimary = false,
        enabled = !content.isResolving,
        tag = "stale_action_commit_and_copy",
        onClick = { onEvent(StaleDraftUiEvent.CommitLoggedAndCopyRemainingClicked) },
      )
    }

    if (content.showCarryForwardPlan) {
      ResolutionActionCard(
        badge = "stash",
        title = "Save for next workout",
        subtitle = "Carry ${content.unloggedSetsCount} planned sets forward into today's Draft",
        isPrimary = true,
        enabled = !content.isResolving,
        tag = "stale_action_carry_forward",
        onClick = { onEvent(StaleDraftUiEvent.CarryForwardPlanClicked) },
      )
    }

    ObsidianCard(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 52.dp)
        .testTag("stale_action_rebase_disabled"),
      containerColor = colors.completed,
      borderColor = colors.border,
      cornerRadius = GitGoodRadii.md,
      contentPadding = PaddingValues(16.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              shape = RoundedCornerShape(GitGoodRadii.xs),
              color = colors.interactive.copy(alpha = 0.5f),
            ) {
              Text(
                text = "rebase",
                style = typography.monoLabelSm.copy(textDecoration = TextDecoration.LineThrough),
                color = colors.inkMuted,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
            Text(
              text = "Continue this workout",
              style = typography.titleMd.copy(textDecoration = TextDecoration.LineThrough),
              color = colors.inkMuted,
            )
          }
          Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            GitGoodIcon(
              icon = GitGoodIconType.CLOSE,
              contentDescription = null,
              tint = colors.inkMuted,
              size = 12.dp,
            )
            Text(text = ">18h", style = typography.monoLabelSm, color = colors.inkMuted)
          }
        }
        Text(
          text = "Past 18h stale cutoff — drop, stash, or discard instead.",
          style = typography.monoLabelSm,
          color = colors.legendary.copy(alpha = 0.85f),
        )
      }
    }

    Surface(
      onClick = { onEvent(StaleDraftUiEvent.DiscardClicked) },
      enabled = !content.isResolving,
      shape = RoundedCornerShape(GitGoodRadii.md),
      color = colors.destructiveSoftFill,
      border = BorderStroke(1.dp, colors.destructiveSoftBorder),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 52.dp)
        .testTag("stale_action_discard"),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Discard",
          style = typography.titleMd,
          color = colors.destructive,
        )
      }
    }
  }
}

@Composable
private fun ResolutionActionCard(
  badge: String,
  title: String,
  subtitle: String,
  isPrimary: Boolean,
  enabled: Boolean,
  tag: String,
  onClick: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val container = if (isPrimary) colors.commit else colors.card
  val border = if (isPrimary) colors.commitHi else colors.borderStrong
  val titleColor = if (isPrimary) colors.inkInverse else colors.inkPrimary
  val subtitleColor = if (isPrimary) colors.inkInverse.copy(alpha = 0.82f) else colors.inkSecondary
  val badgeBg = if (isPrimary) colors.inkInverse.copy(alpha = 0.16f) else colors.xpSoftFill
  val badgeInk = if (isPrimary) colors.inkInverse else colors.xp

  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(GitGoodRadii.md),
    color = if (enabled) container else container.copy(alpha = 0.55f),
    border = BorderStroke(1.dp, border),
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 52.dp)
      .testTag(tag),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.xs),
            color = badgeBg,
          ) {
            Text(
              text = badge,
              style = typography.monoLabelSm,
              color = badgeInk,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
          Text(text = title, style = typography.titleMd, color = titleColor)
        }
        Text(text = "→", style = typography.monoTitleMd, color = titleColor)
      }
      Text(text = subtitle, style = typography.monoLabelSm, color = subtitleColor)
    }
  }
}
