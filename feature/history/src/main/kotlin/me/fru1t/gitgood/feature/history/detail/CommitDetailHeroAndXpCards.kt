package me.fru1t.gitgood.feature.history.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.SetStatusTagPill
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CommitMetadataHeroCard(
  content: CommitDetailContent,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.borderStrong,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(14.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("commit_detail_metadata_card"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = content.zoneLabel,
          style = typography.monoLabelSm,
          color = colors.inkSecondary,
          modifier = Modifier
            .weight(1f)
            .testTag("commit_detail_zone"),
        )
        SetStatusTagPill(
          label = "Season ${content.seasonIdLabel}",
          accent = if (content.isClosedSeason) colors.legendaryHi else colors.xpHi,
        )
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.testTag("commit_detail_summary"),
      ) {
        SetStatusTagPill(label = content.totalDurationLabel, accent = colors.inkSecondary)
        SetStatusTagPill(label = "${content.totalSetsCount} sets", accent = colors.inkSecondary)
        if (content.totalPrCount > 0) {
          SetStatusTagPill(
            label = "${content.totalPrCount} PR",
            accent = colors.legendaryHi,
            leadingIcon = GitGoodIconType.TROPHY,
          )
        }
        SetStatusTagPill(label = content.totalXpLabel, accent = colors.commitHi)
      }

      if (!content.commitNote.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = colors.canvas,
          border = BorderStroke(1.dp, colors.border),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("commit_detail_note"),
        ) {
          Text(
            text = content.commitNote,
            style = typography.bodyMd,
            color = colors.inkSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PostRewardXpCard(content: CommitDetailContent) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.border,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(14.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("commit_detail_ledger_card"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        FlowRow(
          modifier = Modifier.weight(1f),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = "Post-Reward XP",
            style = typography.titleMd.copy(fontWeight = FontWeight.Bold),
            color = colors.inkPrimary,
          )
          if (content.hasAmendDeltas) {
            SetStatusTagPill(
              label = "Amended",
              accent = colors.xpHi,
              modifier = Modifier.testTag("commit_xp_amended_pill"),
            )
          }
          if (content.hasLifetimeOnlyEntries) {
            SetStatusTagPill(
              label = "Lifetime Only",
              accent = colors.legendaryHi,
              modifier = Modifier.testTag("commit_xp_lifetime_only_pill"),
            )
          }
        }
        SetStatusTagPill(label = content.totalXpLabel, accent = colors.commitHi)
      }

      content.netXpSummaries.forEach { row ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (row.muscleId != null) {
              MuscleIcon(muscle = row.muscleId, tint = colors.xp, size = 16.dp)
            }
            Text(
              text = row.label,
              style = typography.bodyMd,
              color = if (row.isBucketB) colors.xpHi else colors.inkPrimary,
            )
          }
          Text(
            text = row.signedXpLabel,
            style = typography.monoBodyMd.copy(fontWeight = FontWeight.Bold),
            color = if (row.netXp >= 0) colors.commitHi else colors.roughDayInk,
          )
        }
      }
    }
  }
}
