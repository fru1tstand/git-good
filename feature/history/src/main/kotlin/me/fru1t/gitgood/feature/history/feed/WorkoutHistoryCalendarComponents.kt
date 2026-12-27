package me.fru1t.gitgood.feature.history.feed

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing

/** Monthly calendar grid showing per-`localDate` commit counts and active recovery bands. */
@Composable
internal fun HistoryCalendarPane(
  content: WorkoutHistoryContent,
  onEvent: (WorkoutHistoryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val weekdays = WorkoutHistoryUiMapper.orderedWeekdays(content.weekStartDay)
  val weeks = content.calendarCells.chunked(7)

  Column(
    modifier = modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp)
      .testTag("history_calendar_pane"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedButton(
        onClick = { onEvent(WorkoutHistoryUiEvent.PreviousMonth) },
        modifier = Modifier.testTag("history_calendar_prev_month"),
      ) {
        Text(text = "< Prev")
      }
      Text(
        text = content.activeYearMonth.toString(),
        modifier = Modifier.testTag("history_calendar_month_label"),
      )
      OutlinedButton(
        onClick = { onEvent(WorkoutHistoryUiEvent.NextMonth) },
        modifier = Modifier.testTag("history_calendar_next_month"),
      ) {
        Text(text = "Next >")
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      weekdays.forEach { day ->
        Text(
          text = WorkoutHistoryUiMapper.formatWeekdayShort(day),
          modifier = Modifier.weight(1f),
        )
      }
    }

    weeks.forEach { week ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        week.forEach { cell ->
          CalendarDayCell(
            cell = cell,
            onClick = { onEvent(WorkoutHistoryUiEvent.CalendarDayClicked(cell)) },
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}

@Composable
private fun CalendarDayCell(
  cell: CalendarDayCellUi,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    tonalElevation = if (cell.isSelectedFilterDate || cell.commitCount > 0) 2.dp else 0.dp,
    modifier = modifier
      .alpha(if (cell.inCurrentMonth) 1f else 0.45f)
      .testTag("history_calendar_day_${cell.date}")
      .clickable(onClick = onClick),
  ) {
    Column(
      modifier = Modifier.padding(4.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(text = cell.dayOfMonth.toString())
      if (cell.commitCount > 0) {
        Text(text = "${cell.commitCount}×")
      }
      if (cell.recoveryModes.isNotEmpty()) {
        Text(text = cell.recoveryModes.first().name.take(3))
      }
    }
  }
}

/** Dialog listing all commits on a multi-commit day or offering retroactive log on an empty day. */
@Composable
internal fun DayCommitPickerDialog(
  state: DayCommitPickerState,
  pickerMode: Boolean,
  onEvent: (WorkoutHistoryUiEvent) -> Unit,
) {
  AlertDialog(
    onDismissRequest = { onEvent(WorkoutHistoryUiEvent.DismissDayPicker) },
    modifier = Modifier.testTag("history_day_picker_dialog"),
    title = { Text(text = "Workouts on ${state.date}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.commits.isEmpty()) {
          Text(text = "No workouts recorded on this date.")
        } else {
          state.commits.forEach { row ->
            OutlinedCard(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("history_day_commit_${row.commitId}")
                .clickable { onEvent(WorkoutHistoryUiEvent.CommitClicked(row.commitId)) },
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text(text = "${row.originSummary} · ${row.zoneLabel}")
                Text(text = "${row.completedSetsCount} sets · +${row.totalXpAwarded} XP")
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
            onEvent(WorkoutHistoryUiEvent.SelectViewMode(HistoryViewMode.FEED))
          },
          modifier = Modifier.testTag("history_day_filter_feed_button"),
        ) {
          Text(text = "Filter Feed")
        }
        TextButton(
          onClick = { onEvent(WorkoutHistoryUiEvent.DismissDayPicker) },
          modifier = Modifier.testTag("history_day_picker_close"),
        ) {
          Text(text = "Close")
        }
      }
    },
  )
}
