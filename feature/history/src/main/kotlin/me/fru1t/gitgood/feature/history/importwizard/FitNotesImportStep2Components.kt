package me.fru1t.gitgood.feature.history.importwizard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing

/** Step 2 — Exercise Mapping & Soft Canonical Consolidation (`View 24`). */
@Composable
internal fun FitNotesStep2MappingContent(
  content: FitNotesImportWizardContent,
  onEvent: (FitNotesImportWizardUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxSize()) {
    LazyColumn(
      modifier = Modifier
        .weight(1f)
        .padding(horizontal = GitGoodSpacing.screenHorizontal)
        .testTag("fitnotes_step2_list"),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item {
        Step2MappingHeader(
          unmappedCount = content.unmappedCount,
          pendingConsolidationCount = content.pendingConsolidationCount,
          onAcceptAllConsolidations = {
            onEvent(FitNotesImportWizardUiEvent.AcceptAllConsolidations)
          },
        )
      }

      if (content.mappingRows.isEmpty()) {
        item {
          OutlinedCard(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("fitnotes_step2_empty_exercises"),
          ) {
            Text(
              text = "No workout exercises to map in this source. Continue to review bodyweight entries.",
              modifier = Modifier.padding(12.dp),
            )
          }
        }
      } else {
        itemsIndexed(
          items = content.mappingRows,
          key = { _, row -> row.importedName },
        ) { index, row ->
          ExerciseMappingRowCard(
            row = row,
            rowIndex = index,
            onEvent = onEvent,
          )
        }
      }
    }

    HorizontalDivider()
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = { onEvent(FitNotesImportWizardUiEvent.PreviousStepClicked) },
        modifier = Modifier
          .weight(1f)
          .testTag("fitnotes_step2_back_button"),
      ) {
        Text(text = "Back")
      }
      Button(
        onClick = { onEvent(FitNotesImportWizardUiEvent.NextStepClicked) },
        enabled = content.canAdvanceStep2,
        modifier = Modifier
          .weight(1f)
          .testTag("fitnotes_step2_next_button"),
      ) {
        Text(text = "Next")
      }
    }
  }
}

@Composable
private fun Step2MappingHeader(
  unmappedCount: Int,
  pendingConsolidationCount: Int,
  onAcceptAllConsolidations: () -> Unit,
) {
  Column(
    modifier = Modifier.padding(top = 12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (unmappedCount > 0) {
      OutlinedCard(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("fitnotes_step2_unmapped_banner"),
      ) {
        Text(
          text = "$unmappedCount unmapped exercise(s) remaining. Map, create, or skip all exercises to continue.",
          modifier = Modifier.padding(12.dp),
        )
      }
    } else {
      OutlinedCard(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("fitnotes_step2_ready_banner"),
      ) {
        Text(
          text = "All exercises resolved. Ready to review deduplication & warmups.",
          modifier = Modifier.padding(12.dp),
        )
      }
    }

    if (pendingConsolidationCount > 0) {
      OutlinedButton(
        onClick = onAcceptAllConsolidations,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("fitnotes_step2_accept_all_consolidations"),
      ) {
        Text(text = "Accept All Consolidations ($pendingConsolidationCount)")
      }
    }
  }
}
