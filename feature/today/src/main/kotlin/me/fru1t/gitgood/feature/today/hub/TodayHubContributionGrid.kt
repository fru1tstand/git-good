package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun ContributionScrollableGrid(
  days: List<ContributionDayUi>,
  scrubbedDay: ContributionDayUi?,
  onScrubbedDayChange: (ContributionDayUi?) -> Unit,
  onDayClick: (ContributionDayUi) -> Unit,
  onSeasonClick: (String) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val density = LocalDensity.current
  val columns = remember(days) { buildContributionColumns(days) }
  val seasonSpans = remember(columns) { buildSeasonSpans(columns) }
  val scrollState = rememberScrollState()
  var didAutoScroll by remember(columns.size) { mutableStateOf(false) }

  // Auto-scroll to the rightmost recent weeks once horizontal overflow is measured.
  LaunchedEffect(columns.size, scrollState.maxValue) {
    if (!didAutoScroll && scrollState.maxValue in 1 until Int.MAX_VALUE) {
      didAutoScroll = true
      scrollState.scrollTo(scrollState.maxValue)
    }
  }

  val gridHeightDp = (CONTRIB_MAX_ROWS * CONTRIB_CELL_SIZE_DP + (CONTRIB_MAX_ROWS - 1) * CONTRIB_CELL_GAP_DP).dp

  Box(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(scrollState)
        .padding(bottom = 4.dp)
        .testTag("today_contribution_grid"),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(CONTRIB_COL_GAP_DP.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          seasonSpans.forEach { span ->
            val spanWidth = (span.columnCount * CONTRIB_CELL_SIZE_DP + (span.columnCount - 1) * CONTRIB_COL_GAP_DP).dp
            Row(
              modifier = Modifier
                .widthIn(min = spanWidth)
                .padding(start = if (span.startsWithCutoff) CONTRIB_CUTOFF_EXTRA_DP.dp else 0.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "${span.seasonCode} ↗",
                style = typography.monoMicro,
                color = colors.legendaryHi,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                  .clip(RoundedCornerShape(4.dp))
                  .clickable(role = Role.Button) { onSeasonClick(span.rawSeasonId) }
                  .padding(horizontal = 2.dp, vertical = 1.dp)
                  .testTag("today_contrib_season_${span.seasonCode}"),
              )
            }
          }
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(CONTRIB_COL_GAP_DP.dp),
          verticalAlignment = Alignment.Top,
          modifier = Modifier.pointerInput(columns, density) {
            detectDragGesturesAfterLongPress(
              onDragStart = { offset ->
                onScrubbedDayChange(resolveContributionDayAtOffset(offset, columns, density))
              },
              onDrag = { change, _ ->
                change.consume()
                onScrubbedDayChange(resolveContributionDayAtOffset(change.position, columns, density))
              },
              onDragCancel = { onScrubbedDayChange(null) },
            )
          },
        ) {
          columns.forEach { col ->
            Row(verticalAlignment = Alignment.Top) {
              if (col.isSeasonCutoff) {
                SeasonCutoffDivider(
                  color = colors.legendary.copy(alpha = 0.6f),
                  heightDp = gridHeightDp,
                  modifier = Modifier.testTag("today_contrib_cutoff_${col.weekIdx}"),
                )
              }
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(CONTRIB_CELL_GAP_DP.dp),
              ) {
                col.days.forEach { day ->
                  CommitStatusCell(
                    day = day,
                    isSelected = scrubbedDay?.localDate == day.localDate,
                    onClick = {
                      onScrubbedDayChange(null)
                      onDayClick(day)
                    },
                  )
                }
                Text(
                  text = if (col.weekIdx == 0) "W${col.weekNum}" else "${col.weekNum}",
                  style = typography.monoMicro,
                  color = colors.inkMuted,
                  maxLines = 1,
                  softWrap = false,
                )
                Text(
                  text = col.monthLabel.ifEmpty { " " },
                  style = typography.monoMicro,
                  color = colors.inkSecondary,
                  maxLines = 1,
                  softWrap = false,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SeasonCutoffDivider(
  color: Color,
  heightDp: Dp,
  modifier: Modifier = Modifier,
) {
  Canvas(
    modifier = modifier
      .padding(start = 1.dp, end = 4.dp)
      .width(1.dp)
      .height(heightDp),
  ) {
    drawLine(
      color = color,
      start = Offset(size.width * 0.5f, 0f),
      end = Offset(size.width * 0.5f, size.height),
      strokeWidth = 1.dp.toPx(),
      pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
    )
  }
}

@Composable
private fun CommitStatusCell(
  day: ContributionDayUi,
  isSelected: Boolean,
  onClick: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val status = resolveDayStatus(day)
  val (fill, border) = when (status) {
    DayCellStatus.COMMIT -> colors.commit to colors.commit
    DayCellStatus.DELOAD -> colors.deload.copy(alpha = 0.45f) to colors.deload
    DayCellStatus.INJURY -> colors.injury.copy(alpha = 0.42f) to colors.injury
    DayCellStatus.VACATION -> colors.vacation.copy(alpha = 0.42f) to colors.vacation
    DayCellStatus.REST -> colors.commitEmpty to colors.border.copy(alpha = 0.6f)
  }
  val shape = RoundedCornerShape(3.dp)

  Box(
    modifier = Modifier
      .size(CONTRIB_CELL_SIZE_DP.dp)
      .zIndex(if (isSelected) 2f else 0f)
      .graphicsLayer {
        val scale = if (isSelected) 1.25f else 1f
        scaleX = scale
        scaleY = scale
      }
      .clip(shape)
      .background(fill)
      .border(
        width = if (isSelected) 1.5.dp else 1.dp,
        color = if (isSelected) colors.inkPrimary else border,
        shape = shape,
      )
      .clickable(role = Role.Button, onClick = onClick)
      .semantics { contentDescription = "${day.localDate} (${day.commitCount} commits)" }
      .testTag("today_contrib_day_${day.localDate}"),
  )
}
