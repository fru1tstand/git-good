package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent

/** Debrief Phase A (`finalizationStatus == PENDING_DEBRIEF`) with Obsidian Forge styling. */
@Composable
internal fun DebriefInputPhase(
  content: DebriefContent,
  onEvent: (DebriefUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("debrief_input_phase"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    ProvisionalRawReceiptCard(
      content = content,
      onSelectSegment = { onEvent(DebriefUiEvent.SelectSegment(it)) },
    )

    content.finalizeError?.let { errorMsg ->
      DebriefInlineErrorBanner(
        message = errorMsg,
        tag = "debrief_finalize_error_banner",
        onRetry = { onEvent(DebriefUiEvent.CloseDebriefAndFinalize) },
        onDismiss = { onEvent(DebriefUiEvent.DismissInlineError) },
      )
    }

    content.inputSaveError?.let { errorMsg ->
      DebriefInlineErrorBanner(
        message = errorMsg,
        tag = "debrief_input_save_error",
        onRetry = null,
        onDismiss = { onEvent(DebriefUiEvent.DismissInlineError) },
      )
    }

    DebriefEffortCard(content = content, onEvent = onEvent)

    if (content.canUpdateTemplate) {
      UpdateTemplateCard(
        templateName = content.workoutTemplateName,
        checked = content.updateTemplateRequested,
        diffLines = content.templateDiffPreviewLines,
        onToggle = { checked -> onEvent(DebriefUiEvent.ToggleUpdateTemplate(checked)) },
      )
    }

    Button(
      onClick = { onEvent(DebriefUiEvent.CloseDebriefAndFinalize) },
      enabled = !content.isFinalizing,
      shape = RoundedCornerShape(GitGoodRadii.lg),
      colors = ButtonDefaults.buttonColors(
        containerColor = colors.commit,
        contentColor = colors.inkInverse,
        disabledContainerColor = colors.interactive,
        disabledContentColor = colors.inkMuted,
      ),
      modifier = Modifier
        .fillMaxWidth()
        .height(54.dp)
        .testTag("debrief_close_finalize_button"),
    ) {
      if (content.isFinalizing) {
        CircularProgressIndicator(
          color = colors.inkPrimary,
          strokeWidth = 2.dp,
          modifier = Modifier
            .size(20.dp)
            .testTag("debrief_finalizing_indicator"),
        )
      } else {
        Text(
          text = "Finalize & Open XP Loot Chest →",
          style = typography.titleMd,
        )
      }
    }
  }
}

@Composable
private fun DebriefInlineErrorBanner(
  message: String,
  tag: String,
  onRetry: (() -> Unit)?,
  onDismiss: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag(tag),
    containerColor = colors.roughDaySurface,
    borderColor = colors.legendarySoftBorder,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        text = message,
        style = typography.bodyMd,
        color = colors.inkPrimary,
      )
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (onRetry != null) {
          Button(
            onClick = onRetry,
            shape = RoundedCornerShape(GitGoodRadii.sm),
            colors = ButtonDefaults.buttonColors(
              containerColor = colors.legendary,
              contentColor = colors.inkInverse,
            ),
            modifier = Modifier.testTag("${tag}_retry"),
          ) {
            Text(text = "Retry Finalization", style = typography.labelSm)
          }
        }
        TextButton(
          onClick = onDismiss,
          colors = ButtonDefaults.textButtonColors(contentColor = colors.inkSecondary),
          modifier = Modifier.testTag("${tag}_dismiss"),
        ) {
          Text(text = "Dismiss", style = typography.labelSm)
        }
      }
    }
  }
}
