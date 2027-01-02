package me.fru1t.gitgood.feature.history.feed

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.ui.theme.GitGoodColors
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private val CALENDAR_CELL_HEIGHT_DP = 54.dp

/** Vertical descending monthly calendar with uniform day cells, sticky headers, and timeline scrubber. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HistoryCalendarPane(
  content: WorkoutHistoryContent,
  onEvent: (WorkoutHistoryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val weekdays = WorkoutHistoryUiMapper.orderedWeekdays(content.weekStartDay)
  val listState = rememberLazyListState()

  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("history_calendar_pane"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 6.dp)
        .testTag("history_calendar_weekday_strip"),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      weekdays.forEach { day ->
        Text(
          text = WorkoutHistoryUiMapper.formatWeekdayShort(day),
          style = typography.monoLabelSm,
          color = colors.inkSecondary,
          textAlign = TextAlign.Center,
          modifier = Modifier.weight(1f),
        )
      }
    }
    HorizontalDivider(color = colors.border)

    Box(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
    ) {
      LazyColumn(
        state = listState,
        modifier = Modifier
          .fillMaxSize()
          .testTag("history_calendar_list"),
        contentPadding = PaddingValues(bottom = 16.dp),
      ) {
        content.calendarMonths.forEach { month ->
          stickyHeader(key = "header_${month.yearMonth}") {
            Surface(
              color = colors.canvas,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("history_calendar_month_header_${month.yearMonth}"),
            ) {
              Column {
                Text(
                  text = month.monthYearLabel,
                  style = typography.titleMd,
                  color = colors.inkPrimary,
                  modifier = Modifier.padding(
                    horizontal = GitGoodSpacing.screenHorizontal,
                    vertical = 8.dp,
                  ),
                )
                HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
              }
            }
          }

          itemsIndexed(
            items = month.weeks,
            key = { idx, _ -> "week_${month.yearMonth}_$idx" },
          ) { _, week ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 2.dp),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              week.forEach { cell ->
                if (cell == null) {
                  Spacer(
                    modifier = Modifier
                      .weight(1f)
                      .height(CALENDAR_CELL_HEIGHT_DP),
                  )
                } else {
                  CalendarDayCell(
                    cell = cell,
                    pickerMode = content.pickerMode,
                    onClick = { onEvent(WorkoutHistoryUiEvent.CalendarDayClicked(cell.date)) },
                    modifier = Modifier.weight(1f),
                  )
                }
              }
            }
          }
        }
      }

      HistoryCalendarTimelineScrubber(
        months = content.calendarMonths,
        listState = listState,
        modifier = Modifier.align(Alignment.CenterEnd),
      )
    }
  }
}

@Composable
private fun CalendarDayCell(
  cell: CalendarDayCellUi,
  pickerMode: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val hasActivity = cell.workingSetsCount > 0 || cell.commitCount > 0
  val setsDisplay = when {
    cell.workingSetsCount > 0 -> cell.workingSetsCount
    cell.commitCount > 0 -> cell.completedSetsCount
    else -> 0
  }
  val containerColor = when {
    cell.isFuture -> colors.completed.copy(alpha = 0.55f)
    hasActivity -> colors.commitSoftFill
    else -> colors.card
  }
  val borderColor = when {
    cell.isSelectedFilterDate -> colors.xpHi
    cell.isToday -> colors.xp
    hasActivity -> colors.commitSoftBorder
    else -> colors.border
  }
  val borderWidth = if (cell.isToday || cell.isSelectedFilterDate) 1.5.dp else 1.dp
  val isClickable = !cell.isFuture && (!pickerMode || cell.commitCount > 0)

  Surface(
    shape = RoundedCornerShape(GitGoodRadii.sm),
    color = containerColor,
    border = BorderStroke(borderWidth, borderColor),
    modifier = modifier
      .height(CALENDAR_CELL_HEIGHT_DP)
      .clip(RoundedCornerShape(GitGoodRadii.sm))
      .then(if (isClickable) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
      .testTag("history_calendar_day_${cell.date}"),
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 3.dp, vertical = 4.dp),
    ) {
      Text(
        text = cell.dayOfMonth.toString(),
        style = typography.monoLabelSm,
        color = if (cell.isFuture) colors.inkMuted else colors.inkPrimary,
        maxLines = 1,
        modifier = Modifier.align(Alignment.TopCenter),
      )

      if (setsDisplay > 0) {
        Text(
          text = setsDisplay.toString(),
          style = typography.monoBodyMd.copy(fontWeight = FontWeight.Bold),
          color = colors.commitHi,
          maxLines = 1,
          softWrap = false,
          modifier = Modifier
            .align(Alignment.Center)
            .padding(top = 10.dp),
        )
      }

      val activeRecoveryMode = EffectiveRecoveryMode.resolvePrecedence(cell.recoveryModes)
      if (activeRecoveryMode != EffectiveRecoveryMode.NONE) {
        Box(
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth(0.72f)
            .height(3.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(resolveRecoveryColor(activeRecoveryMode, colors))
            .testTag("history_calendar_recovery_${cell.date}"),
        )
      }
    }
  }
}

private fun resolveRecoveryColor(mode: EffectiveRecoveryMode, colors: GitGoodColors) = when (mode) {
  EffectiveRecoveryMode.NONE -> colors.inkMuted
  EffectiveRecoveryMode.DELOAD -> colors.deload
  EffectiveRecoveryMode.INJURY -> colors.injury
  EffectiveRecoveryMode.VACATION -> colors.vacation
  EffectiveRecoveryMode.LAYOFF_REENTRY -> colors.layoff
}
