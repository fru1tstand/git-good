package me.fru1t.gitgood.feature.library.list

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.library.ConsolidationSuggestion
import me.fru1t.gitgood.core.ui.components.horizontalEdgeFade
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing

@Composable
internal fun BulkVisibilityBar(
  selectedCount: Int,
  isMutating: Boolean,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 4.dp)
      .testTag("library_bulk_bar"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "$selectedCount selected",
        modifier = Modifier.testTag("library_bulk_count"),
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = { onEvent(ExerciseLibraryUiEvent.BulkHideSelectedClicked) },
          enabled = selectedCount > 0 && !isMutating,
          modifier = Modifier.testTag("library_bulk_hide_button"),
        ) {
          Text(text = "Hide Selected")
        }
        Button(
          onClick = { onEvent(ExerciseLibraryUiEvent.BulkUnhideSelectedClicked) },
          enabled = selectedCount > 0 && !isMutating,
          modifier = Modifier.testTag("library_bulk_unhide_button"),
        ) {
          Text(text = "Unhide Selected")
        }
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
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 4.dp)
      .testTag("library_consolidation_banner"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(text = "Consolidation Suggestion (${suggestions.size})")
      Text(text = "${first.currentName} -> ${first.suggestedCanonicalName}")
      Text(text = first.reason)
      val actionsScrollState = rememberScrollState()
      Row(
        modifier = Modifier
          .horizontalEdgeFade(actionsScrollState)
          .horizontalScroll(actionsScrollState),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
          Text(text = "Ignore")
        }
        OutlinedButton(
          onClick = {
            onEvent(
              ExerciseLibraryUiEvent.ConsolidationRenameMineClicked(
                exerciseId = first.exerciseId,
                newCanonicalName = first.suggestedCanonicalName,
              ),
            )
          },
          enabled = !isMutating,
          modifier = Modifier.testTag("library_consolidation_rename_mine"),
        ) {
          Text(text = "Rename Mine")
        }
        Button(
          onClick = {
            onEvent(ExerciseLibraryUiEvent.ConsolidationBatchRenameFamilyClicked(first.familyId))
          },
          enabled = !isMutating,
          modifier = Modifier.testTag("library_consolidation_batch_rename"),
        ) {
          Text(text = "Batch-Rename Family")
        }
      }
    }
  }
}
