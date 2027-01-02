package me.fru1t.gitgood.feature.library.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.components.ObsidianActionButton
import me.fru1t.gitgood.core.ui.components.ObsidianActionButtonDefaults
import me.fru1t.gitgood.core.ui.components.ObsidianButtonSize
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun MergeExerciseModal(
  modal: MergeModalState,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val filteredTargets = modal.candidates.filter { candidate ->
    val q = modal.targetQuery.trim().lowercase()
    q.isEmpty() || candidate.canonicalName.lowercase().contains(q)
  }
  val preview = modal.preview
  val confirmEnabled = preview != null && preview.reactiveCompatible && !modal.isPreviewLoading && !modal.isMerging

  ModalScrimScaffold(
    title = "Merge \"${modal.sourceName}\"",
    dismissBehavior = ScrimDismissBehavior.CLOSE,
    onDismiss = { onEvent(ExerciseLibraryUiEvent.DismissMergeModal) },
    modifier = Modifier.testTag("library_merge_modal"),
    footer = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ObsidianActionButton(
          label = "Cancel",
          onClick = { onEvent(ExerciseLibraryUiEvent.DismissMergeModal) },
          size = ObsidianButtonSize.CARD,
          modifier = Modifier
            .weight(1f)
            .testTag("library_merge_cancel_button"),
        )
        ObsidianActionButton(
          label = if (modal.isMerging) "Merging..." else "Confirm Merge",
          onClick = { onEvent(ExerciseLibraryUiEvent.ConfirmMergeClicked) },
          enabled = confirmEnabled,
          size = ObsidianButtonSize.CARD,
          colors = ObsidianActionButtonDefaults.primary(
            containerColor = colors.xp,
            contentColor = colors.inkInverse,
          ),
          modifier = Modifier
            .weight(1f)
            .testTag("library_merge_confirm_button"),
        )
      }
    },
  ) {
    if (modal.isPreviewLoading) {
      Text(
        text = "Checking merge compatibility...",
        style = typography.monoLabelSm,
        color = colors.inkSecondary,
        modifier = Modifier.testTag("library_merge_preview_loading"),
      )
    }
    if (preview != null) {
      ObsidianCard(
        containerColor = colors.card,
        borderColor = if (preview.reactiveCompatible) colors.xpSoftBorder else colors.destructiveSoftBorder,
        cornerRadius = GitGoodRadii.md,
        contentPadding = PaddingValues(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("library_merge_preview_card"),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(text = "Target: ${preview.targetName}", style = typography.titleMd, color = colors.inkPrimary)
          Text(
            text = "Impact: ${preview.historicalSetCount} historical sets · " +
              "${preview.affectedTemplateCount} templates affected",
            style = typography.monoLabelSm,
            color = colors.inkSecondary,
          )
          if (!preview.reactiveCompatible) {
            Text(
              text = preview.blockingReason
                ?: "Blocked: Reactive metrics are incompatible and cannot be merged.",
              style = typography.labelSm,
              color = colors.destructive,
              modifier = Modifier.testTag("library_merge_reactive_blocked_error"),
            )
          }
          if (preview.calibrationResetWarning) {
            Text(
              text = "Warning: Anchor unit classes differ — target calibration will reset.",
              style = typography.labelSm,
              color = colors.legendaryHi,
              modifier = Modifier.testTag("library_merge_calibration_warning"),
            )
          }
        }
      }
    }
    if (modal.errorMessage != null) {
      Text(
        text = modal.errorMessage,
        style = typography.labelSm,
        color = colors.destructive,
        modifier = Modifier.testTag("library_merge_submit_error"),
      )
    }
    Text(
      text = "Select target exercise to receive all commits, drafts, and templates:",
      style = typography.bodyMd,
      color = colors.inkSecondary,
    )
    OutlinedTextField(
      value = modal.targetQuery,
      onValueChange = { onEvent(ExerciseLibraryUiEvent.MergeTargetQueryChanged(it)) },
      placeholder = { Text(text = "Filter target exercises", style = typography.bodyMd, color = colors.inkMuted) },
      singleLine = true,
      shape = RoundedCornerShape(GitGoodRadii.md),
      colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colors.card,
        unfocusedContainerColor = colors.card,
        focusedBorderColor = colors.xp,
        unfocusedBorderColor = colors.border,
      ),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("library_merge_target_search"),
    )
    filteredTargets.take(15).forEach { candidate ->
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clickable { onEvent(ExerciseLibraryUiEvent.MergeTargetSelected(candidate.id)) }
          .padding(vertical = 4.dp)
          .testTag("library_merge_candidate_${candidate.id}"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        RadioButton(
          selected = modal.selectedTargetId == candidate.id,
          onClick = { onEvent(ExerciseLibraryUiEvent.MergeTargetSelected(candidate.id)) },
        )
        Column {
          Text(text = candidate.canonicalName, style = typography.bodyMd, color = colors.inkPrimary)
          Text(text = "${candidate.familyName} · ${candidate.equipmentLabel}", style = typography.monoMicro, color = colors.inkMuted)
        }
      }
    }
  }
}
