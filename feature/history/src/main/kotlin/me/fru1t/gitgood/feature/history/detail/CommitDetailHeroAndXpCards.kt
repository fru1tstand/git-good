package me.fru1t.gitgood.feature.history.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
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
  onCopyToToday: () -> Unit,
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
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = content.localDateLabel,
            style = typography.titleLg,
            color = colors.inkPrimary,
            modifier = Modifier.testTag("commit_detail_date"),
          )
          Text(
            text = content.zoneLabel,
            style = typography.monoLabelSm,
            color = colors.inkMuted,
          )
        }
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

      OutlinedButton(
        onClick = onCopyToToday,
        enabled = !content.isCopying,
        shape = RoundedCornerShape(GitGoodRadii.md),
        border = BorderStroke(1.dp, colors.xpSoftBorder),
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = colors.xpSoftFill,
          contentColor = colors.xpHi,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .height(44.dp)
          .testTag("commit_detail_copy_to_today_button"),
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          GitGoodIcon(
            icon = GitGoodIconType.COPY,
            contentDescription = null,
            tint = colors.xpHi,
            size = 16.dp,
          )
          Text(
            text = if (content.isCopying) "Copying..." else "Copy to Today",
            style = typography.bodyMd.copy(fontWeight = FontWeight.Bold),
          )
        }
      }
    }
  }
}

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
        Text(
          text = "Post-Reward XP",
          style = typography.titleMd.copy(fontWeight = FontWeight.Bold),
          color = colors.inkPrimary,
        )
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

      if (content.ledgerEntries.isNotEmpty()) {
        HorizontalDivider(color = colors.border)
        Text(
          text = "LEDGER HISTORY",
          style = typography.monoMicro,
          color = colors.inkMuted,
        )
        content.ledgerEntries.forEach { entry ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("commit_ledger_${entry.id}"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val seasonTag = if (entry.countsTowardSeasonal) "" else " [Lifetime only]"
            Text(
              text = "${entry.description}$seasonTag",
              style = typography.labelSm,
              color = colors.inkSecondary,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = entry.signedXpLabel,
              style = typography.monoLabelSm,
              color = if (entry.signedXpLabel.startsWith("-")) colors.roughDayInk else colors.inkSecondary,
            )
          }
        }
      }
    }
  }
}
