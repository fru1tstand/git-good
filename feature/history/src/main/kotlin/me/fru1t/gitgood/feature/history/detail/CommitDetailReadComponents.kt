package me.fru1t.gitgood.feature.history.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.ObsidianActionButton
import me.fru1t.gitgood.core.ui.components.ObsidianActionButtonDefaults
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
        ObsidianActionButton(
          label = "Amend Commit",
          onClick = { onEvent(CommitDetailUiEvent.EnterAmendMode) },
          colors = ObsidianActionButtonDefaults.secondary(),
          cornerRadius = GitGoodRadii.sm,
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
          modifier = Modifier
            .weight(1f)
            .testTag("commit_detail_amend_button"),
        )
        ObsidianActionButton(
          label = if (content.isDeleting) "Deleting..." else "Delete Commit",
          enabled = !content.isDeleting,
          onClick = { onEvent(CommitDetailUiEvent.RequestDeleteCommit) },
          colors = ObsidianActionButtonDefaults.destructiveSoft(),
          cornerRadius = GitGoodRadii.sm,
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
          modifier = Modifier
            .weight(1f)
            .testTag("commit_detail_delete_button"),
        )
      }
    }
  }
}
