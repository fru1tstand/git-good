package me.fru1t.gitgood.feature.history.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter
import java.util.Locale
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private val PICKER_DATE_FORMATTER: DateTimeFormatter =
  DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

/** Dialog listing all commits on a multi-commit day or offering retroactive log on an empty day. */
@Composable
internal fun DayCommitPickerDialog(
  state: DayCommitPickerState,
  pickerMode: Boolean,
  onEvent: (WorkoutHistoryUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  AlertDialog(
    onDismissRequest = { onEvent(WorkoutHistoryUiEvent.DismissDayPicker) },
    containerColor = colors.elevated,
    modifier = Modifier.testTag("history_day_picker_dialog"),
    title = {
      Text(
        text = "Workouts on ${PICKER_DATE_FORMATTER.format(state.date)}",
        style = typography.titleMd,
        color = colors.inkPrimary,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.commits.isEmpty()) {
          Text(
            text = "No workouts recorded on this date.",
            style = typography.bodyMd,
            color = colors.inkSecondary,
          )
        } else {
          state.commits.forEach { row ->
            ObsidianCard(
              onClick = { onEvent(WorkoutHistoryUiEvent.CommitClicked(row.commitId)) },
              containerColor = colors.card,
              borderColor = colors.borderStrong,
              contentPadding = PaddingValues(10.dp),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("history_day_commit_${row.commitId}"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(
                  modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                  verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                  Text(
                    text = row.title,
                    style = typography.titleMd,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = row.subtitleLine,
                    style = typography.monoLabelSm,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Text(
                  text = row.xpLabel,
                  style = typography.monoLabelSm,
                  color = if (row.prCount > 0) colors.legendaryHi else colors.commitHi,
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      if (!pickerMode) {
        Button(
          onClick = { onEvent(WorkoutHistoryUiEvent.LogPastWorkoutForDate(state.date)) },
          modifier = Modifier.testTag("history_day_log_retro_button"),
        ) {
          Text(text = "+ Log Past Workout")
        }
      }
    },
    dismissButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(
          onClick = {
            onEvent(WorkoutHistoryUiEvent.FilterByDate(state.date))
            onEvent(WorkoutHistoryUiEvent.DismissDayPicker)
          },
          modifier = Modifier.testTag("history_day_filter_feed_button"),
        ) {
          Text(text = "Filter Feed", color = colors.xpHi)
        }
        TextButton(
          onClick = { onEvent(WorkoutHistoryUiEvent.DismissDayPicker) },
          modifier = Modifier.testTag("history_day_picker_close"),
        ) {
          Text(text = "Close", color = colors.inkSecondary)
        }
      }
    },
  )
}
