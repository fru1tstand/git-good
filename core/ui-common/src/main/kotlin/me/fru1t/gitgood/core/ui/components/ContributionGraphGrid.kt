package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import java.time.LocalDate
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

// Scale rendered squares up to 16.dp while keeping model/hit-test math aligned with CONTRIB_CELL_SIZE_DP.
private const val GRID_RENDER_SCALE = 16f / CONTRIB_CELL_SIZE_DP
private val RENDERED_CELL_SIZE_DP: Dp = (CONTRIB_CELL_SIZE_DP * GRID_RENDER_SCALE).dp
private val RENDERED_CELL_GAP_DP: Dp = (CONTRIB_CELL_GAP_DP * GRID_RENDER_SCALE).dp
private val RENDERED_COL_GAP_DP: Dp = (CONTRIB_COL_GAP_DP * GRID_RENDER_SCALE).dp
private val RENDERED_CUTOFF_EXTRA_DP: Dp = (CONTRIB_CUTOFF_EXTRA_DP * GRID_RENDER_SCALE).dp

/**
 * Horizontally scrollable contribution matrix anchored with the active week at far-right,
 * supporting clickable season quarter headers, long-press scrub selection, and parameterized tags.
 */
@Composable
fun ContributionScrollableGrid(
  days: List<ContributionDayUi>,
  onDayClick: (ContributionDayUi) -> Unit,
  onSeasonClick: (String) -> Unit,
  modifier: Modifier = Modifier,
  scrubbedDay: ContributionDayUi? = null,
  onScrubbedDayChange: (ContributionDayUi?) -> Unit = {},
  todayDate: LocalDate? = null,
  tagPrefix: String = "today",
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val density = LocalDensity.current
  val weekLabelStyle = remember(typography) {
    typography.monoMicro.copy(fontSize = 10.sp, lineHeight = 12.sp, letterSpacing = 0.sp)
  }
  val gridHeightDp = RENDERED_CELL_SIZE_DP * CONTRIB_MAX_ROWS + RENDERED_CELL_GAP_DP * (CONTRIB_MAX_ROWS - 1)

  BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
    val viewportWidth = maxWidth
    val scaledWidthDp = viewportWidth.value / GRID_RENDER_SCALE
    val rightmostWeekStart = remember(days, todayDate) { resolveRightmostWeekStart(days, todayDate) }
    val minWeeks = remember(scaledWidthDp, rightmostWeekStart, todayDate) { computeMinWeeksToFillWidth(scaledWidthDp, rightmostWeekStart, todayDate) }
    val columns = remember(days, todayDate, minWeeks) { buildContributionColumns(days = days, todayDate = todayDate, minWeeks = minWeeks) }
    val seasonSpans = remember(columns) { buildSeasonSpans(columns) }
    val monthSpans = remember(columns) { buildMonthSpans(columns) }
    val scrollState = rememberScrollState()
    var didAutoScroll by remember(columns.size, viewportWidth, rightmostWeekStart) { mutableStateOf(false) }

    LaunchedEffect(columns.size, viewportWidth, rightmostWeekStart, scrollState.maxValue) {
      if (!didAutoScroll && scrollState.maxValue in 1 until Int.MAX_VALUE) {
        didAutoScroll = true
        scrollState.scrollTo(scrollState.maxValue)
      }
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(scrollState)
        .padding(bottom = 4.dp)
        .testTag("${tagPrefix}_contribution_grid"),
    ) {
      Box(modifier = Modifier.widthIn(min = viewportWidth), contentAlignment = Alignment.CenterEnd) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          SeasonHeaderRow(spans = seasonSpans, onSeasonClick = onSeasonClick, tagPrefix = tagPrefix)

          Row(
            horizontalArrangement = Arrangement.spacedBy(RENDERED_COL_GAP_DP),
            verticalAlignment = Alignment.Top,
            modifier = Modifier.pointerInput(columns, density) {
              detectDragGesturesAfterLongPress(
                onDragStart = { offset ->
                  val unscaled = Offset(offset.x / GRID_RENDER_SCALE, offset.y / GRID_RENDER_SCALE)
                  onScrubbedDayChange(resolveContributionDayAtOffset(unscaled, columns, density))
                },
                onDrag = { change, _ ->
                  change.consume()
                  val unscaled = Offset(change.position.x / GRID_RENDER_SCALE, change.position.y / GRID_RENDER_SCALE)
                  onScrubbedDayChange(resolveContributionDayAtOffset(unscaled, columns, density))
                },
                onDragCancel = { onScrubbedDayChange(null) },
              )
            },
          ) {
            columns.forEach { col ->
              Row(verticalAlignment = Alignment.Top) {
                if (col.isSeasonCutoff) {
                  SeasonCutoffDivider(
                    color = colors.legendary.copy(alpha = 0.65f),
                    heightDp = gridHeightDp,
                    modifier = Modifier.testTag("${tagPrefix}_contrib_cutoff_${col.seasonCode}"),
                  )
                }
                Column(
                  modifier = Modifier.width(RENDERED_CELL_SIZE_DP),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(RENDERED_CELL_GAP_DP),
                ) {
                  col.cells.forEach { cell ->
                    CommitStatusCell(
                      cell = cell,
                      isSelected = !cell.isFuture && scrubbedDay?.localDate == cell.day.localDate,
                      tagPrefix = tagPrefix,
                      onClick = { onScrubbedDayChange(null); onDayClick(cell.day) },
                    )
                  }
                  Text(
                    text = if (col.weekIdx == 0) "W${col.weekNum}" else "${col.weekNum}",
                    style = weekLabelStyle,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.wrapContentWidth(
                      align = if (col.weekIdx == 0) Alignment.Start else Alignment.CenterHorizontally,
                      unbounded = true,
                    ),
                  )
                }
              }
            }
          }

          MonthLabelRow(spans = monthSpans, style = typography.monoLabelSm)
        }
      }
    }
  }
}

@Composable
private fun SeasonHeaderRow(spans: List<SeasonSpanUi>, onSeasonClick: (String) -> Unit, tagPrefix: String) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Row(horizontalArrangement = Arrangement.spacedBy(RENDERED_COL_GAP_DP), verticalAlignment = Alignment.CenterVertically) {
    spans.forEachIndexed { idx, span ->
      val spanWidth = (computeSpanWidthDp(span.columnCount, if (span.startsWithCutoff) 1 else 0) * GRID_RENDER_SCALE).dp
      val isLastNarrow = idx == spans.lastIndex && span.columnCount <= 4
      Box(
        modifier = Modifier
          .width(spanWidth)
          .padding(start = if (span.startsWithCutoff && !isLastNarrow) RENDERED_CUTOFF_EXTRA_DP else 0.dp),
        contentAlignment = if (isLastNarrow) Alignment.CenterEnd else Alignment.CenterStart,
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = (if (isLastNarrow) Modifier.wrapContentWidth(Alignment.End, unbounded = true) else Modifier)
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(GitGoodRadii.xs))
            .clickable(role = Role.Button) { onSeasonClick(span.rawSeasonId) }
            .padding(horizontal = 4.dp)
            .testTag("${tagPrefix}_contrib_season_${span.seasonCode}"),
        ) {
          Text(
            text = "${span.seasonCode} ↗",
            style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
            color = colors.legendaryHi,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun MonthLabelRow(spans: List<MonthSpanUi>, style: TextStyle) {
  val colors = GitGoodTheme.colors
  Row(horizontalArrangement = Arrangement.spacedBy(RENDERED_COL_GAP_DP), verticalAlignment = Alignment.CenterVertically) {
    spans.forEachIndexed { idx, span ->
      val spanWidth = (computeSpanWidthDp(span.columnCount, span.cutoffCount) * GRID_RENDER_SCALE).dp
      val isLastNarrow = idx == spans.lastIndex && span.columnCount <= 2
      Box(
        modifier = Modifier
          .width(spanWidth)
          .padding(start = if (span.startsWithCutoff && !isLastNarrow) RENDERED_CUTOFF_EXTRA_DP else 0.dp),
        contentAlignment = if (isLastNarrow) Alignment.CenterEnd else Alignment.CenterStart,
      ) {
        Text(
          text = span.label.ifEmpty { " " },
          style = style,
          color = colors.inkSecondary,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Clip,
          modifier = if (isLastNarrow) Modifier.wrapContentWidth(Alignment.End, unbounded = true) else Modifier,
        )
      }
    }
  }
}

@Composable
private fun SeasonCutoffDivider(color: Color, heightDp: Dp, modifier: Modifier = Modifier) {
  Canvas(modifier = modifier.width(RENDERED_CUTOFF_EXTRA_DP).height(heightDp)) {
    val lineX = size.width * 0.35f
    drawLine(
      color = color, start = Offset(lineX, 0f), end = Offset(lineX, size.height),
      strokeWidth = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
    )
  }
}

@Composable
private fun CommitStatusCell(cell: ContributionCellUi, isSelected: Boolean, tagPrefix: String, onClick: () -> Unit) {
  val colors = GitGoodTheme.colors
  val day = cell.day
  val shape = RoundedCornerShape(4.dp)
  if (cell.isFuture) {
    Box(
      modifier = Modifier
        .size(RENDERED_CELL_SIZE_DP)
        .clip(shape)
        .background(colors.commitEmpty.copy(alpha = 0.28f))
        .border(1.dp, colors.border.copy(alpha = 0.28f), shape)
        // Register an in-bounds pointer node so adjacent cells cannot steal taps on upcoming days.
        .pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent() } } }
        .semantics { contentDescription = "${day.localDate} (upcoming)" }
        .testTag("${tagPrefix}_contrib_future_${day.localDate}"),
    )
    return
  }

  val (fill, border) = when (resolveDayStatus(day)) {
    DayCellStatus.COMMIT -> colors.commit to colors.commit
    DayCellStatus.DELOAD -> colors.deload.copy(alpha = 0.45f) to colors.deload
    DayCellStatus.INJURY -> colors.injury.copy(alpha = 0.42f) to colors.injury
    DayCellStatus.VACATION -> colors.vacation.copy(alpha = 0.42f) to colors.vacation
    DayCellStatus.REST -> colors.commitEmpty to if (cell.isToday) colors.borderStrong else colors.border.copy(alpha = 0.6f)
  }
  Box(
    modifier = Modifier
      .size(RENDERED_CELL_SIZE_DP)
      .zIndex(if (isSelected) 2f else 0f)
      .graphicsLayer { val s = if (isSelected) 1.2f else 1f; scaleX = s; scaleY = s }
      .clip(shape)
      .background(fill)
      .border(if (isSelected) 1.5.dp else 1.dp, if (isSelected) colors.inkPrimary else border, shape)
      .clickable(role = Role.Button, onClick = onClick)
      .semantics { contentDescription = "${day.localDate} (${day.commitCount} commits)" }
      .testTag("${tagPrefix}_contrib_day_${day.localDate}"),
  )
}
