package me.fru1t.gitgood.feature.library.list

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.library.ConsolidationSuggestion
import me.fru1t.gitgood.core.ui.components.ObsidianActionButton
import me.fru1t.gitgood.core.ui.components.ObsidianActionButtonDefaults
import me.fru1t.gitgood.core.ui.components.ObsidianButtonSize
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.horizontalEdgeFade
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun BulkVisibilityBar(
  selectedCount: Int,
  isMutating: Boolean,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    containerColor = colors.elevated,
    borderColor = colors.xpSoftBorder,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(12.dp),
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 4.dp)
      .testTag("library_bulk_bar"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "$selectedCount selected",
        style = typography.monoLabelSm,
        color = colors.xpHi,
        modifier = Modifier.testTag("library_bulk_count"),
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ObsidianActionButton(
          label = "Hide Selected",
          onClick = { onEvent(ExerciseLibraryUiEvent.BulkHideSelectedClicked) },
          enabled = selectedCount > 0 && !isMutating,
          size = ObsidianButtonSize.COMPACT,
          modifier = Modifier.testTag("library_bulk_hide_button"),
        )
        ObsidianActionButton(
          label = "Unhide Selected",
          onClick = { onEvent(ExerciseLibraryUiEvent.BulkUnhideSelectedClicked) },
          enabled = selectedCount > 0 && !isMutating,
          size = ObsidianButtonSize.COMPACT,
          colors = ObsidianActionButtonDefaults.primary(
            containerColor = colors.commit,
            contentColor = colors.inkInverse,
          ),
          modifier = Modifier.testTag("library_bulk_unhide_button"),
        )
      }
    }
  }
}

@Composable
internal fun ConsolidationSuggestionBanner(
  suggestions: List<ConsolidationSuggestion>,
  isMutating: Boolean,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val first = suggestions.firstOrNull() ?: return
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    containerColor = colors.xpSoftFill,
    borderColor = colors.xpSoftBorder,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(12.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("library_consolidation_banner"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(
        text = "Consolidation Suggestion (${suggestions.size})",
        style = typography.titleMd,
        color = colors.xpHi,
      )
      Text(
        text = "${first.currentName} -> ${first.suggestedCanonicalName}",
        style = typography.bodyMd,
        color = colors.inkPrimary,
      )
      Text(
        text = first.reason,
        style = typography.labelSm,
        color = colors.inkSecondary,
      )
      val actionsScrollState = rememberScrollState()
      Row(
        modifier = Modifier
          .horizontalEdgeFade(actionsScrollState)
          .horizontalScroll(actionsScrollState),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TextButton(
          onClick = {
            onEvent(
              ExerciseLibraryUiEvent.ConsolidationIgnoreClicked(
                exerciseId = first.exerciseId,
                suggestedCanonicalName = first.suggestedCanonicalName,
              ),
            )
          },
          enabled = !isMutating,
          modifier = Modifier.testTag("library_consolidation_ignore"),
        ) {
          Text(text = "Ignore", style = typography.labelSm, color = colors.inkSecondary)
        }
        ObsidianActionButton(
          label = "Rename Mine",
          onClick = {
            onEvent(
              ExerciseLibraryUiEvent.ConsolidationRenameMineClicked(
                exerciseId = first.exerciseId,
                newCanonicalName = first.suggestedCanonicalName,
              ),
            )
          },
          enabled = !isMutating,
          size = ObsidianButtonSize.COMPACT,
          modifier = Modifier.testTag("library_consolidation_rename_mine"),
        )
        ObsidianActionButton(
          label = "Batch-Rename Family",
          onClick = { onEvent(ExerciseLibraryUiEvent.ConsolidationBatchRenameFamilyClicked(first.familyId)) },
          enabled = !isMutating,
          size = ObsidianButtonSize.COMPACT,
          colors = ObsidianActionButtonDefaults.primary(
            containerColor = colors.xp,
            contentColor = colors.inkInverse,
          ),
          modifier = Modifier.testTag("library_consolidation_batch_rename"),
        )
      }
    }
  }
}
