package me.fru1t.gitgood.feature.debrief.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent

@Composable
internal fun DebriefHeaderRow(
  content: DebriefContent,
  isFinalized: Boolean,
  showIntroSkip: Boolean,
  onSkipIntro: () -> Unit,
  onReplay: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
      Text(
        text = resolveSubPhaseEyebrow(content),
        style = typography.monoMicro,
        color = if (!isFinalized) colors.commitHi else colors.xpHi,
      )
      Text(
        text = resolveHeaderTitle(content),
        style = typography.titleLg,
        color = colors.inkPrimary,
        modifier = Modifier.testTag("debrief_header_title"),
      )
    }

    if (isFinalized) {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showIntroSkip) {
          Surface(
            onClick = onSkipIntro,
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = colors.interactive,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.testTag("debrief_intro_skip_button"),
          ) {
            Text(
              text = "Skip ⏭",
              style = typography.monoMicro,
              color = colors.inkSecondary,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            )
          }
        }
        if (content.lootChest != null) {
          Surface(
            onClick = onReplay,
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = colors.interactive,
            border = BorderStroke(1.dp, colors.borderStrong),
            modifier = Modifier.testTag("debrief_replay_button"),
          ) {
            Text(
              text = "↻ Replay",
              style = typography.monoMicro,
              color = colors.legendaryHi,
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun PendingReadOnlyDebriefNotice(
  onDoneClicked: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = Modifier.fillMaxWidth(),
    containerColor = colors.roughDaySurface,
    borderColor = colors.roughDayBorder.copy(alpha = 0.5f),
  ) {
    Text(
      text = "Segment is awaiting finalization.",
      style = typography.bodyMd,
      color = colors.roughDayInk,
      modifier = Modifier.testTag("debrief_pending_readonly_notice"),
    )
  }
  Button(
    onClick = onDoneClicked,
    shape = RoundedCornerShape(GitGoodRadii.lg),
    colors = ButtonDefaults.buttonColors(
      containerColor = colors.interactive,
      contentColor = colors.inkPrimary,
    ),
    modifier = Modifier
      .fillMaxWidth()
      .height(50.dp)
      .testTag("debrief_done_button"),
  ) {
    Text(text = "Done · Return to Today Hub", style = typography.titleMd)
  }
}

@Composable
internal fun FinalizedActionsFooter(
  content: DebriefContent,
  onEvent: (DebriefUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_finalized_actions"),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (content.isReadOnlyHistory) {
      OutlinedButton(
        onClick = { onEvent(DebriefUiEvent.AmendCommitClicked) },
        shape = RoundedCornerShape(GitGoodRadii.lg),
        border = BorderStroke(1.dp, colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.inkPrimary),
        modifier = Modifier
          .weight(1f)
          .height(52.dp)
          .testTag("debrief_amend_commit_button"),
      ) {
        Text(text = "Amend Commit", style = typography.labelSm)
      }
    }

    Button(
      onClick = { onEvent(DebriefUiEvent.DoneClicked) },
      shape = RoundedCornerShape(GitGoodRadii.lg),
      colors = ButtonDefaults.buttonColors(
        containerColor = colors.interactive,
        contentColor = colors.inkPrimary,
      ),
      border = BorderStroke(1.dp, colors.borderStrong),
      modifier = Modifier
        .weight(if (content.isReadOnlyHistory) 1.3f else 1f)
        .height(52.dp)
        .testTag("debrief_done_button"),
    ) {
      Text(
        text = if (content.isReadOnlyHistory) "Done" else "Done · Return to Today Hub",
        style = typography.titleMd,
      )
    }
  }
}

private fun resolveSubPhaseEyebrow(content: DebriefContent): String = when {
  content.finalizationStatus == FinalizationStatus.PENDING_DEBRIEF -> "SAVED · PENDING DEBRIEF"
  content.launchMode == DebriefLaunchMode.HISTORY_REPLAY -> "FINALIZED COMMIT · REPLAY"
  content.launchMode == DebriefLaunchMode.PENDING_LOOTBOX -> "FINALIZED · REWARDS READY"
  else -> "FINALIZED COMMIT · RECEIPT"
}

private fun resolveHeaderTitle(content: DebriefContent): String = when {
  content.finalizationStatus == FinalizationStatus.PENDING_DEBRIEF -> "Post-Workout Debrief"
  content.launchMode == DebriefLaunchMode.PENDING_LOOTBOX -> "Pending Loot Chest"
  content.launchMode == DebriefLaunchMode.HISTORY_REPLAY -> "Debrief Replay"
  else -> "XP Loot Chest & Receipt"
}
