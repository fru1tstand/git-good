package me.fru1t.gitgood.feature.history.importwizard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.contracts.history.ImportPreview
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing

/** Step 1 — Format Selection, SAF File Picking & Parse Diagnostics (`View 24`). */
@Composable
internal fun FitNotesStep1SourceContent(
  content: FitNotesImportWizardContent,
  onEvent: (FitNotesImportWizardUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxSize()) {
    Column(
      modifier = Modifier
        .weight(1f)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(text = "Select FitNotes Source Format")
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = content.selectedFormat == FitNotesSourceFormat.FITNOTES_SQLITE,
          onClick = { onEvent(FitNotesImportWizardUiEvent.SelectFormat(FitNotesSourceFormat.FITNOTES_SQLITE)) },
          label = { Text(text = "FitNotes Backup (.fitnotes)") },
          modifier = Modifier.testTag("fitnotes_format_sqlite"),
        )
        FilterChip(
          selected = content.selectedFormat == FitNotesSourceFormat.FITNOTES_CSV,
          onClick = { onEvent(FitNotesImportWizardUiEvent.SelectFormat(FitNotesSourceFormat.FITNOTES_CSV)) },
          label = { Text(text = "FitNotes CSV Exports") },
          modifier = Modifier.testTag("fitnotes_format_csv"),
        )
      }

      if (content.selectedFormat == FitNotesSourceFormat.FITNOTES_SQLITE) {
        FileSlotCard(
          title = "FitNotes SQLite Backup (.fitnotes)",
          selectedUri = content.sqliteUri,
          pickButtonLabel = "Pick .fitnotes Backup File",
          pickTag = "fitnotes_pick_sqlite_button",
          uriTag = "fitnotes_sqlite_uri_text",
          clearTag = "fitnotes_clear_sqlite_button",
          onPick = { onEvent(FitNotesImportWizardUiEvent.PickFileClicked(FilePickerTarget.SQLITE_BACKUP)) },
          onClear = { onEvent(FitNotesImportWizardUiEvent.ClearSelectedFile(FilePickerTarget.SQLITE_BACKUP)) },
        )
      } else {
        FileSlotCard(
          title = "FitNotes Workout CSV (Optional if Body CSV selected)",
          selectedUri = content.workoutCsvUri,
          pickButtonLabel = "Pick FitNotes Workout CSV",
          pickTag = "fitnotes_pick_workout_csv_button",
          uriTag = "fitnotes_workout_csv_uri_text",
          clearTag = "fitnotes_clear_workout_csv_button",
          onPick = { onEvent(FitNotesImportWizardUiEvent.PickFileClicked(FilePickerTarget.WORKOUT_CSV)) },
          onClear = { onEvent(FitNotesImportWizardUiEvent.ClearSelectedFile(FilePickerTarget.WORKOUT_CSV)) },
        )
        FileSlotCard(
          title = "FitNotes Body Tracker CSV (Optional)",
          selectedUri = content.bodyTrackerCsvUri,
          pickButtonLabel = "Pick FitNotes Body Tracker CSV",
          pickTag = "fitnotes_pick_body_csv_button",
          uriTag = "fitnotes_body_csv_uri_text",
          clearTag = "fitnotes_clear_body_csv_button",
          onPick = { onEvent(FitNotesImportWizardUiEvent.PickFileClicked(FilePickerTarget.BODY_TRACKER_CSV)) },
          onClear = { onEvent(FitNotesImportWizardUiEvent.ClearSelectedFile(FilePickerTarget.BODY_TRACKER_CSV)) },
        )
      }

      if (content.isInspecting) {
        OutlinedCard(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("fitnotes_step1_inspecting_card"),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(text = "Inspecting selected FitNotes source...")
            LinearProgressIndicator(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("fitnotes_step1_inspecting_progress"),
            )
          }
        }
      }

      val inspectError = content.inspectError
      if (inspectError != null) {
        OutlinedCard(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("fitnotes_step1_error_banner"),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(text = "Parse Diagnostic Error")
            Text(
              text = inspectError,
              modifier = Modifier.testTag("fitnotes_step1_error_text"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = { onEvent(FitNotesImportWizardUiEvent.ReInspectClicked) },
                modifier = Modifier.testTag("fitnotes_step1_retry_inspect_button"),
              ) {
                Text(text = "Retry Inspect")
              }
              TextButton(
                onClick = { onEvent(FitNotesImportWizardUiEvent.DismissInspectError) },
                modifier = Modifier.testTag("fitnotes_step1_dismiss_error_button"),
              ) {
                Text(text = "Dismiss")
              }
            }
          }
        }
      }

      val preview = content.preview
      if (preview != null) {
        Step1DiagnosticsCard(
          preview = preview,
          hasImportableRows = content.hasImportablePreviewRows,
        )
      } else if (!content.hasSelectedSourceFile && !content.isInspecting && inspectError == null) {
        OutlinedCard(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("fitnotes_step1_empty_selection_card"),
        ) {
          Text(
            text = "Select a .fitnotes backup or at least one FitNotes CSV file to inspect before importing.",
            modifier = Modifier.padding(12.dp),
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
        onClick = { onEvent(FitNotesImportWizardUiEvent.CloseWizardClicked) },
        modifier = Modifier
          .weight(1f)
          .testTag("fitnotes_step1_cancel_button"),
      ) {
        Text(text = "Cancel")
      }
      Button(
        onClick = { onEvent(FitNotesImportWizardUiEvent.NextStepClicked) },
        enabled = content.canAdvanceStep1,
        modifier = Modifier
          .weight(1f)
          .testTag("fitnotes_step1_next_button"),
      ) {
        Text(text = "Next")
      }
    }
  }
}

@Composable
private fun FileSlotCard(
  title: String,
  selectedUri: String?,
  pickButtonLabel: String,
  pickTag: String,
  uriTag: String,
  clearTag: String,
  onPick: () -> Unit,
  onClear: () -> Unit,
) {
  OutlinedCard(modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = title)
      if (!selectedUri.isNullOrBlank()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = selectedUri,
            modifier = Modifier
              .weight(1f)
              .testTag(uriTag),
          )
          TextButton(
            onClick = onClear,
            modifier = Modifier.testTag(clearTag),
          ) {
            Text(text = "Clear")
          }
        }
      }
      Button(
        onClick = onPick,
        modifier = Modifier
          .fillMaxWidth()
          .testTag(pickTag),
      ) {
        Text(text = pickButtonLabel)
      }
    }
  }
}

@Composable
private fun Step1DiagnosticsCard(
  preview: ImportPreview,
  hasImportableRows: Boolean,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("fitnotes_step1_diagnostics_card"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(text = "Parse Diagnostics (${preview.sourceFormat.name})")
      val dateRangeText = if (preview.earliestLocalDate != null && preview.latestLocalDate != null) {
        "${preview.earliestLocalDate} → ${preview.latestLocalDate}"
      } else {
        "No workout sessions"
      }
      Text(
        text = "Date Range: $dateRangeText",
        modifier = Modifier.testTag("fitnotes_step1_date_range"),
      )
      Text(
        text = "Exercises: ${preview.totalExercises} · Sets: ${preview.totalSets}",
        modifier = Modifier.testTag("fitnotes_step1_workout_counts"),
      )
      Text(
        text = "Bodyweight entries: ${preview.totalBodyweightRows}",
        modifier = Modifier.testTag("fitnotes_step1_bodyweight_count"),
      )
      Text(
        text = "Ignored non-bodyweight tape measurements: ${preview.ignoredNonBodyweightRowsCount}",
        modifier = Modifier.testTag("fitnotes_step1_ignored_tape_count"),
      )
      Text(
        text = "Timed sessions: ${preview.timedSessionsCount} · Comments preserved: ${preview.commentsCount}",
        modifier = Modifier.testTag("fitnotes_step1_metadata_counts"),
      )
      if (!hasImportableRows) {
        Text(
          text = "No workout sets or bodyweight entries found to import.",
          modifier = Modifier.testTag("fitnotes_step1_empty_preview_banner"),
        )
      }
    }
  }
}
