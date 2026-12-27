package me.fru1t.gitgood.feature.history.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Inline `git commit --amend` editor UI (`View 22`) styled in Obsidian Forge. */
@Composable
internal fun CommitDetailAmendBody(
  content: CommitDetailContent,
  draft: AmendDraftState,
  onEvent: (CommitDetailUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("commit_amend_body"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = "Editing Commit (--amend)",
      style = typography.titleMd.copy(fontWeight = FontWeight.Bold),
      color = colors.xpHi,
    )

    OutlinedTextField(
      value = draft.commitNote,
      onValueChange = { onEvent(CommitDetailUiEvent.AmendCommitNoteChanged(it)) },
      label = { Text(text = "Commit Note", style = typography.labelSm) },
      colors = amendTextFieldColors(),
      shape = RoundedCornerShape(GitGoodRadii.sm),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("amend_commit_note_input"),
    )

    draft.segments.forEach { segment ->
      AmendSegmentCard(
        segment = segment,
        totalSegments = draft.segments.size,
        unitSystem = content.unitSystem,
        onEvent = onEvent,
      )
    }

    val validationErr = content.amendValidationError
    if (validationErr != null) {
      ObsidianCard(
        containerColor = colors.destructiveSoftFill,
        borderColor = colors.destructiveSoftBorder,
        contentPadding = PaddingValues(12.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("amend_validation_error_banner"),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(text = validationErr, style = typography.bodyMd, color = colors.destructive)
          if (draft.totalSetCount == 0) {
            OutlinedButton(
              onClick = { onEvent(CommitDetailUiEvent.RequestDeleteCommit) },
              border = BorderStroke(1.dp, colors.destructiveSoftBorder),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.destructive),
              modifier = Modifier.testTag("amend_zero_set_delete_button"),
            ) {
              Text(text = "Delete Commit Instead", style = typography.labelSm)
            }
          }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = { onEvent(CommitDetailUiEvent.CancelAmendMode) },
        enabled = !content.isSavingAmend,
        shape = RoundedCornerShape(GitGoodRadii.md),
        border = BorderStroke(1.dp, colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = colors.interactive,
          contentColor = colors.inkPrimary,
        ),
        modifier = Modifier
          .weight(1f)
          .testTag("amend_cancel_button"),
      ) {
        Text(text = "Cancel Amend", style = typography.labelSm)
      }
      Button(
        onClick = { onEvent(CommitDetailUiEvent.SaveAmendClicked) },
        enabled = !content.isSavingAmend,
        shape = RoundedCornerShape(GitGoodRadii.md),
        colors = ButtonDefaults.buttonColors(
          containerColor = colors.commit,
          contentColor = colors.inkInverse,
        ),
        modifier = Modifier
          .weight(1f)
          .testTag("amend_save_button"),
      ) {
        Text(
          text = if (content.isSavingAmend) "Saving..." else "Save Amend",
          style = typography.labelSm.copy(fontWeight = FontWeight.Bold),
        )
      }
    }
  }
}
