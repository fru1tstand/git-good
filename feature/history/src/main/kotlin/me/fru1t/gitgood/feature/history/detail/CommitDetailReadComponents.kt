package me.fru1t.gitgood.feature.history.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Read-only Obsidian Forge display of Commit Hero, Workout Segments, and Post-Reward XP. */
@Composable
internal fun CommitDetailReadBody(
  content: CommitDetailContent,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("commit_detail_read_body"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    CommitMetadataHeroCard(content = content)

    content.segments.forEach { segment ->
      CommitSegmentReadCard(segment = segment)
    }

    if (content.netXpSummaries.isNotEmpty()) {
      PostRewardXpCard(content = content)
    }
  }
}

@Composable
internal fun NoticeBannerCard(
  text: String,
  accent: Color,
  bg: Color,
  border: Color,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val typography = GitGoodTheme.typography
  ObsidianCard(
    containerColor = bg,
    borderColor = border,
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = text,
        style = typography.labelSm,
        color = accent,
        modifier = Modifier.weight(1f),
      )
      TextButton(onClick = onDismiss) {
        Text(text = "Dismiss", style = typography.labelSm, color = accent)
      }
    }
  }
}

@Composable
internal fun CommitDetailHeaderOverflowMenu(
  content: CommitDetailContent,
  onEvent: (CommitDetailUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var expanded by remember { mutableStateOf(false) }
  val actionsEnabled = !content.isCopying && !content.isDeleting

  Box {
    Surface(
      onClick = { expanded = true },
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = colors.card,
      border = BorderStroke(1.dp, colors.borderStrong),
      modifier = Modifier
        .size(44.dp)
        .testTag("commit_detail_header_overflow_trigger"),
    ) {
      Box(contentAlignment = Alignment.Center) {
        GitGoodIcon(
          icon = GitGoodIconType.MORE_VERT,
          contentDescription = "More actions",
          tint = colors.inkPrimary,
          size = 20.dp,
        )
      }
    }

    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      containerColor = colors.elevated,
    ) {
      CommitDetailOverflowItem(
        label = if (content.isCopying) "Copying..." else "Copy to Today",
        enabled = actionsEnabled,
        textColor = if (actionsEnabled) colors.inkPrimary else colors.inkMuted,
        testTag = "commit_detail_menu_copy_to_today",
        onClick = {
          expanded = false
          onEvent(CommitDetailUiEvent.CopyToTodayClicked)
        },
      )
      CommitDetailOverflowItem(
        label = "Amend Commit",
        enabled = actionsEnabled,
        textColor = if (actionsEnabled) colors.inkPrimary else colors.inkMuted,
        testTag = "commit_detail_menu_amend",
        onClick = {
          expanded = false
          onEvent(CommitDetailUiEvent.EnterAmendMode)
        },
      )
      CommitDetailOverflowItem(
        label = if (content.isDeleting) "Deleting..." else "Delete Commit",
        enabled = actionsEnabled,
        textColor = if (actionsEnabled) colors.destructive else colors.inkMuted,
        testTag = "commit_detail_menu_delete",
        onClick = {
          expanded = false
          onEvent(CommitDetailUiEvent.RequestDeleteCommit)
        },
      )
    }
  }
}

@Composable
private fun CommitDetailOverflowItem(
  label: String,
  enabled: Boolean,
  textColor: Color,
  testTag: String,
  onClick: () -> Unit,
) {
  DropdownMenuItem(
    text = {
      Text(
        text = label,
        style = GitGoodTheme.typography.bodyMd,
        color = textColor,
      )
    },
    enabled = enabled,
    onClick = onClick,
    modifier = Modifier.testTag(testTag),
  )
}
