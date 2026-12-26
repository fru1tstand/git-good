package me.fru1t.gitgood.feature.history.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Read-only Obsidian Forge display of Commit Hero, Workout Segments, Post-Reward XP, and Footer. */
@Composable
internal fun CommitDetailReadBody(
  content: CommitDetailContent,
  onEvent: (CommitDetailUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("commit_detail_read_body"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    CommitMetadataHeroCard(
      content = content,
      onCopyToToday = { onEvent(CommitDetailUiEvent.CopyToTodayClicked) },
    )

    content.segments.forEach { segment ->
      CommitSegmentReadCard(segment = segment)
    }

    if (content.netXpSummaries.isNotEmpty() || content.ledgerEntries.isNotEmpty()) {
      PostRewardXpCard(content = content)
    }

    CommitManagementFooter(content = content, onEvent = onEvent)
  }
}

@Composable
private fun CommitManagementFooter(
  content: CommitDetailContent,
  onEvent: (CommitDetailUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  HorizontalDivider(color = colors.border)
  ObsidianCard(
    containerColor = colors.completed,
    borderColor = colors.border,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(12.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        text = "COMMIT MANAGEMENT",
        style = typography.monoMicro,
        color = colors.inkMuted,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = { onEvent(CommitDetailUiEvent.EnterAmendMode) },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          border = BorderStroke(1.dp, colors.borderStrong),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.interactive,
            contentColor = colors.inkPrimary,
          ),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
          modifier = Modifier
            .weight(1f)
            .height(42.dp)
            .testTag("commit_detail_amend_button"),
        ) {
          Text(
            text = "Amend Commit",
            style = typography.labelSm.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
          )
        }
        OutlinedButton(
          onClick = { onEvent(CommitDetailUiEvent.RequestDeleteCommit) },
          enabled = !content.isDeleting,
          shape = RoundedCornerShape(GitGoodRadii.sm),
          border = BorderStroke(1.dp, colors.destructiveSoftBorder),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.destructiveSoftFill,
            contentColor = colors.destructive,
          ),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
          modifier = Modifier
            .weight(1f)
            .height(42.dp)
            .testTag("commit_detail_delete_button"),
        ) {
          Text(
            text = if (content.isDeleting) "Deleting..." else "Delete Commit",
            style = typography.labelSm.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
          )
        }
      }
    }
  }
}
