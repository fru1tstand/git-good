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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.history.ImportProgress
import me.fru1t.gitgood.core.contracts.history.ImportStage
import me.fru1t.gitgood.core.contracts.history.ImportSummaryCard
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing

/** Step 4 — Atomic Batch Replay Progress, Cancel Rollback & Summary Card (`View 24`). */
@Composable
internal fun FitNotesStep4ExecutionContent(
  content: FitNotesImportWizardContent,
  onEvent: (FitNotesImportWizardUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val summaryCard = content.summaryCard
  val importError = content.importError

  Column(modifier = modifier.fillMaxSize()) {
    Column(
      modifier = Modifier
        .weight(1f)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      when {
        summaryCard != null -> Step4SummaryCard(summary = summaryCard)
        importError != null -> Step4ErrorCard(error = importError)
        else -> Step4ProgressCard(progress = content.importProgress)
      }
    }

    HorizontalDivider()
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      when {
        summaryCard != null -> {
          Button(
            onClick = { onEvent(FitNotesImportWizardUiEvent.DoneClicked) },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("fitnotes_step4_done_button"),
          ) {
            Text(text = "Done")
          }
        }
        importError != null -> {
          OutlinedButton(
            onClick = { onEvent(FitNotesImportWizardUiEvent.BackToReviewClicked) },
            modifier = Modifier
              .weight(1f)
              .testTag("fitnotes_step4_back_to_review_button"),
          ) {
            Text(text = "Back to Review")
          }
          Button(
            onClick = { onEvent(FitNotesImportWizardUiEvent.RetryImportClicked) },
            modifier = Modifier
              .weight(1f)
              .testTag("fitnotes_step4_retry_button"),
          ) {
            Text(text = "Retry Import")
          }
        }
        else -> {
          OutlinedButton(
            onClick = { onEvent(FitNotesImportWizardUiEvent.CancelActiveImportClicked) },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("fitnotes_step4_cancel_button"),
          ) {
            Text(text = "Cancel")
          }
        }
      }
    }
  }
}

@Composable
private fun Step4ProgressCard(progress: ImportProgress?) {
  val activeStage = progress?.stage ?: ImportStage.PARSING
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("fitnotes_step4_progress_card"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = FitNotesImportWizardUiMapper.formatStageLabel(progress),
        modifier = Modifier.testTag("fitnotes_step4_stage_label"),
      )
      if (activeStage == ImportStage.REPLAYING && (progress?.totalItems ?: 0) > 0) {
        val total = progress!!.totalItems.coerceAtLeast(1)
        val fraction = (progress.completedItems.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        LinearProgressIndicator(
          progress = { fraction },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("fitnotes_step4_progress_bar"),
        )
      } else {
        LinearProgressIndicator(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("fitnotes_step4_progress_bar"),
        )
      }
      progress?.message?.takeIf { it.isNotBlank() }?.let { msg ->
        Text(
          text = msg,
          modifier = Modifier.testTag("fitnotes_step4_progress_message"),
        )
      }
      HorizontalDivider()
      ImportStage.entries.forEach { stage ->
        val marker = when {
          stage.ordinal < activeStage.ordinal -> "[Done]"
          stage == activeStage -> "[Active]"
          else -> "[Pending]"
        }
        Text(
          text = "$marker ${stage.name}",
          modifier = Modifier.testTag("fitnotes_stage_${stage.name.lowercase()}"),
        )
      }
    }
  }
}

@Composable
private fun Step4ErrorCard(
  error: String,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("fitnotes_step4_error_banner"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "Import Failed (Rolled Back Safely)")
      Text(
        text = error,
        modifier = Modifier.testTag("fitnotes_step4_error_text"),
      )
      Text(text = "No partial commits or XP changes were written to your database.")
    }
  }
}

@Composable
private fun Step4SummaryCard(summary: ImportSummaryCard) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("fitnotes_step4_summary_card"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = "Import Complete (${summary.sourceFormat.name})",
        modifier = Modifier.testTag("fitnotes_summary_title"),
      )
      Text(
        text = "Imported Commits: ${summary.importedCommitsCount}",
        modifier = Modifier.testTag("fitnotes_summary_commits"),
      )
      Text(
        text = "Imported Sets: ${summary.importedSetsCount}",
        modifier = Modifier.testTag("fitnotes_summary_sets"),
      )
      Text(
        text = "Preserved Comments: ${summary.importedCommentsCount}",
        modifier = Modifier.testTag("fitnotes_summary_comments"),
      )
      Text(
        text = "Imported Bodyweight Entries: ${summary.importedBodyweightCount}",
        modifier = Modifier.testTag("fitnotes_summary_bodyweight"),
      )
      Text(
        text = "Timed Sessions (WorkoutTime): ${summary.importedTimedSessionsCount}",
        modifier = Modifier.testTag("fitnotes_summary_timed_sessions"),
      )
      Text(
        text = "Skipped Duplicates: ${summary.skippedDuplicatesCount}",
        modifier = Modifier.testTag("fitnotes_summary_duplicates"),
      )
      Text(
        text = "Ignored Non-Bodyweight Tape Rows: ${summary.ignoredNonBodyweightRowsCount}",
        modifier = Modifier.testTag("fitnotes_summary_ignored_tape"),
      )
      val coldStartText = if (summary.musclesExitingColdStart.isEmpty()) {
        "None"
      } else {
        summary.musclesExitingColdStart.joinToString(", ") {
          FitNotesImportWizardUiMapper.formatMuscleName(it)
        }
      }
      Text(
        text = "Muscles Exiting Cold-Start: $coldStartText",
        modifier = Modifier.testTag("fitnotes_summary_cold_start"),
      )
      Text(
        text = "Athlete Levels: Lifetime Lv.${summary.resultingLifetimeAthleteLevel} · Seasonal Lv.${summary.resultingCurrentSeasonalAthleteLevel}",
        modifier = Modifier.testTag("fitnotes_summary_levels"),
      )
    }
  }
}
