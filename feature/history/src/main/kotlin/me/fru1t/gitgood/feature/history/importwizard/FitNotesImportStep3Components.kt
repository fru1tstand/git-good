package me.fru1t.gitgood.feature.history.importwizard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing

/** Step 3 — Deduplication Summary & `< 65%` `[W]` Warmup Inference Review (`View 24`). */
@Composable
internal fun FitNotesStep3ReviewContent(
  content: FitNotesImportWizardContent,
  onEvent: (FitNotesImportWizardUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val activeWarmups = content.activeWarmupRows
  val groupedWarmups = activeWarmups.groupBy { it.importedExerciseName }

  Column(modifier = modifier.fillMaxSize()) {
    LazyColumn(
      modifier = Modifier
        .weight(1f)
        .padding(horizontal = GitGoodSpacing.screenHorizontal)
        .testTag("fitnotes_step3_list"),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      val cancelledMessage = content.cancelledRollbackMessage
      if (cancelledMessage != null) {
        item {
          OutlinedCard(
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 12.dp)
              .testTag("fitnotes_import_cancelled_banner"),
          ) {
            Text(text = cancelledMessage, modifier = Modifier.padding(12.dp))
          }
        }
      }

      item {
        Step3DedupSummaryCard(
          summary = content.dedupSummary,
          expanded = content.dedupDetailsExpanded,
          onToggleExpanded = { onEvent(FitNotesImportWizardUiEvent.ToggleDedupDetails) },
          modifier = Modifier.padding(top = if (cancelledMessage == null) 12.dp else 0.dp),
        )
      }

      if (content.dedupSummary.isAllDuplicates) {
        item {
          OutlinedCard(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("fitnotes_all_duplicates_banner"),
          ) {
            Text(
              text = "All rows already imported — 0 net-new workouts, sets, or bodyweight entries remain.",
              modifier = Modifier.padding(12.dp),
            )
          }
        }
      }

      item {
        Step3WarmupHeaderCard(
          hasWarmups = activeWarmups.isNotEmpty(),
          allEnabled = content.allWarmupsEnabled,
          totalCandidates = activeWarmups.size,
          selectedWarmups = activeWarmups.count { it.isWarmup },
          onSetAll = { enabled -> onEvent(FitNotesImportWizardUiEvent.SetAllWarmups(enabled)) },
        )
      }

      if (groupedWarmups.isEmpty()) {
        item {
          OutlinedCard(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("fitnotes_step3_no_warmups"),
          ) {
            Text(
              text = "No < 65% top-set warmup candidates detected.",
              modifier = Modifier.padding(12.dp),
            )
          }
        }
      } else {
        items(items = groupedWarmups.entries.toList(), key = { it.key }) { (exerciseName, rows) ->
          WarmupExerciseGroupCard(
            exerciseName = exerciseName,
            rows = rows,
            onToggleExerciseAll = { enabled ->
              onEvent(FitNotesImportWizardUiEvent.SetExerciseWarmups(exerciseName, enabled))
            },
            onToggleRow = { rowKey -> onEvent(FitNotesImportWizardUiEvent.ToggleWarmupRow(rowKey)) },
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
          .testTag("fitnotes_step3_back_button"),
      ) { Text(text = "Back") }
      Button(
        onClick = { onEvent(FitNotesImportWizardUiEvent.StartImportClicked) },
        enabled = content.canStartImport,
        modifier = Modifier
          .weight(1f)
          .testTag("fitnotes_step3_start_import_button"),
      ) { Text(text = "Start Import") }
    }
  }
}

@Composable
private fun Step3DedupSummaryCard(
  summary: Step3DedupSummary,
  expanded: Boolean,
  onToggleExpanded: () -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("fitnotes_step3_dedup_card"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = "Deduplication Summary")
        TextButton(
          onClick = onToggleExpanded,
          modifier = Modifier.testTag("fitnotes_step3_dedup_toggle"),
        ) { Text(text = if (expanded) "Hide Details" else "Show Details") }
      }
      Text(
        text = "Net-New Sets: ${summary.netNewSetsCount} · Duplicate Sets Skipped: ${summary.duplicateSetsCount}",
        modifier = Modifier.testTag("fitnotes_step3_sets_summary"),
      )
      if (expanded) {
        Text(
          text = "Net-New Commits: ${summary.netNewCommitsCount} · Duplicate Commits Skipped: ${summary.duplicateCommitsCount}",
          modifier = Modifier.testTag("fitnotes_step3_commits_summary"),
        )
        Text(
          text = "Bodyweight Entries to Import: ${summary.netNewBodyweightCount}",
          modifier = Modifier.testTag("fitnotes_step3_bodyweight_summary"),
        )
        if (summary.skippedExercisesCount > 0) {
          Text(
            text = "Exercises marked Skip: ${summary.skippedExercisesCount}",
            modifier = Modifier.testTag("fitnotes_step3_skipped_exercises_summary"),
          )
        }
      }
    }
  }
}
