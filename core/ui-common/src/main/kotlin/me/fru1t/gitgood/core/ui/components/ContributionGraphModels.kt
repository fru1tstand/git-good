package me.fru1t.gitgood.core.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.SeasonId

/** Single day entry rendered in [ContributionGraphSection] and [ContributionScrollableGrid]. */
@Immutable
data class ContributionDayUi(
  val localDate: LocalDate,
  val commitCount: Int,
  val xpAwarded: Int,
  val recoveryModes: List<EffectiveRecoveryMode>,
)

internal const val CONTRIB_CELL_SIZE_DP = 14f
internal const val CONTRIB_CELL_GAP_DP = 3f
internal const val CONTRIB_COL_GAP_DP = 3f
internal const val CONTRIB_CUTOFF_EXTRA_DP = 6f
internal const val CONTRIB_MAX_ROWS = 7
private const val MAX_VIEWPORT_FILL_WEEKS = 104

internal data class ContributionCellUi(
  val day: ContributionDayUi,
  val isFuture: Boolean = false,
  val isToday: Boolean = false,
)

internal data class ContributionWeekColumnUi(
  val weekIdx: Int,
  val weekStart: LocalDate,
  val weekNum: Int,
  val seasonCode: String,
  val rawSeasonId: String,
  val monthLabel: String,
  val isSeasonCutoff: Boolean,
  val cells: List<ContributionCellUi>,
)

internal data class SeasonSpanUi(
  val seasonCode: String,
  val rawSeasonId: String,
  val columnCount: Int,
  val startsWithCutoff: Boolean,
)

internal data class MonthSpanUi(
  val label: String,
  val columnCount: Int,
  val cutoffCount: Int,
  val startsWithCutoff: Boolean,
)

internal enum class DayCellStatus(val badgeLabel: String) {
  COMMIT("COMMIT"),
  DELOAD("DELOAD"),
  INJURY("INJURY"),
  VACATION("VACATION"),
  REST("REST DAY"),
}

internal fun resolveDayStatus(day: ContributionDayUi): DayCellStatus = when {
  day.commitCount > 0 -> DayCellStatus.COMMIT
  EffectiveRecoveryMode.DELOAD in day.recoveryModes -> DayCellStatus.DELOAD
  EffectiveRecoveryMode.INJURY in day.recoveryModes -> DayCellStatus.INJURY
  EffectiveRecoveryMode.VACATION in day.recoveryModes -> DayCellStatus.VACATION
  else -> DayCellStatus.REST
}

internal fun resolveRightmostWeekStart(
  days: List<ContributionDayUi>,
  todayDate: LocalDate? = null,
): LocalDate? {
  val resolvedToday = todayDate ?: days.maxOfOrNull { it.localDate } ?: return null
  val latestDate = days.maxOfOrNull { it.localDate }?.takeIf { it.isAfter(resolvedToday) } ?: resolvedToday
  return latestDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
}

internal fun computeMinWeeksToFillWidth(
  availableWidthDp: Float,
  rightmostWeekStart: LocalDate? = null,
  todayDate: LocalDate? = null,
): Int {
  if (!availableWidthDp.isFinite() || availableWidthDp <= CONTRIB_CELL_SIZE_DP) return 1
  val colStride = CONTRIB_CELL_SIZE_DP + CONTRIB_COL_GAP_DP
  if (rightmostWeekStart == null) {
    return ((availableWidthDp + CONTRIB_COL_GAP_DP) / colStride).toInt().coerceIn(1, MAX_VIEWPORT_FILL_WEEKS)
  }
  var weeks = 1
  var usedWidth = CONTRIB_CELL_SIZE_DP
  var currentStart: LocalDate = rightmostWeekStart
  var currentSeason = SeasonId.fromLocalDate(resolveWeekAnchorDate(currentStart, todayDate))
  while (weeks < MAX_VIEWPORT_FILL_WEEKS) {
    val prevStart = currentStart.minusWeeks(1)
    val prevSeason = SeasonId.fromLocalDate(resolveWeekAnchorDate(prevStart, todayDate))
    val cutoffExtra = if (prevSeason != currentSeason) CONTRIB_CUTOFF_EXTRA_DP else 0f
    val nextWidth = usedWidth + colStride + cutoffExtra
    if (nextWidth > availableWidthDp) break
    usedWidth = nextWidth
    weeks += 1
    currentStart = prevStart
    currentSeason = prevSeason
  }
  return weeks
}

internal fun computeSpanWidthDp(columnCount: Int, cutoffCount: Int): Float =
  columnCount * CONTRIB_CELL_SIZE_DP +
    (columnCount - 1).coerceAtLeast(0) * CONTRIB_COL_GAP_DP +
    cutoffCount * CONTRIB_CUTOFF_EXTRA_DP

private fun resolveWeekAnchorDate(weekStart: LocalDate, todayDate: LocalDate?): LocalDate {
  val weekEnd = weekStart.plusDays((CONTRIB_MAX_ROWS - 1).toLong())
  return if (todayDate != null && !todayDate.isBefore(weekStart) && todayDate.isBefore(weekEnd)) {
    todayDate
  } else {
    weekEnd
  }
}

internal fun buildContributionColumns(
  days: List<ContributionDayUi>,
  todayDate: LocalDate? = null,
  minWeeks: Int = 1,
): List<ContributionWeekColumnUi> {
  val resolvedToday = todayDate ?: days.maxOfOrNull { it.localDate } ?: return emptyList()
  val rightmostWeekStart = resolveRightmostWeekStart(days, resolvedToday) ?: return emptyList()
  val earliestDate = days.minOfOrNull { it.localDate } ?: resolvedToday
  val earliestHistoryWeekStart = earliestDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
  val historyWeeks = (ChronoUnit.WEEKS.between(earliestHistoryWeekStart, rightmostWeekStart).toInt() + 1)
    .coerceAtLeast(1)
  val totalWeeks = maxOf(historyWeeks, minWeeks.coerceAtLeast(1))
  val firstWeekStart = rightmostWeekStart.minusWeeks((totalWeeks - 1).toLong())

  val dayByDate = days.associateBy { it.localDate }
  var prevMonth = -1
  var prevSeasonCode: String? = null

  return (0 until totalWeeks).map { idx ->
    val weekStart = firstWeekStart.plusWeeks(idx.toLong())
    val anchorDate = resolveWeekAnchorDate(weekStart, resolvedToday)
    val seasonId = SeasonId.fromLocalDate(anchorDate)
    val seasonCode = "S${seasonId.year}Q${seasonId.quarter}"
    val monthValue = anchorDate.monthValue
    val monthLabel = if (monthValue != prevMonth) {
      anchorDate.month.getDisplayName(TextStyle.SHORT, Locale.US).uppercase(Locale.US)
    } else {
      ""
    }
    val isCutoff = prevSeasonCode != null && prevSeasonCode != seasonCode
    prevMonth = monthValue
    prevSeasonCode = seasonCode

    val cells = (0 until CONTRIB_MAX_ROWS).map { dayOffset ->
      val date = weekStart.plusDays(dayOffset.toLong())
      ContributionCellUi(
        day = dayByDate[date] ?: ContributionDayUi(
          localDate = date,
          commitCount = 0,
          xpAwarded = 0,
          recoveryModes = emptyList(),
        ),
        isFuture = date.isAfter(resolvedToday),
        isToday = date == resolvedToday,
      )
    }

    ContributionWeekColumnUi(
      weekIdx = idx,
      weekStart = weekStart,
      weekNum = anchorDate.get(WeekFields.ISO.weekOfWeekBasedYear()),
      seasonCode = seasonCode,
      rawSeasonId = seasonId.value,
      monthLabel = monthLabel,
      isSeasonCutoff = isCutoff,
      cells = cells,
    )
  }
}

internal fun buildSeasonSpans(columns: List<ContributionWeekColumnUi>): List<SeasonSpanUi> {
  if (columns.isEmpty()) return emptyList()
  val spans = mutableListOf<SeasonSpanUi>()
  columns.forEach { col ->
    val last = spans.lastOrNull()
    if (last != null && last.seasonCode == col.seasonCode) {
      spans[spans.lastIndex] = last.copy(columnCount = last.columnCount + 1)
    } else {
      spans += SeasonSpanUi(
        seasonCode = col.seasonCode,
        rawSeasonId = col.rawSeasonId,
        columnCount = 1,
        startsWithCutoff = col.isSeasonCutoff,
      )
    }
  }
  return spans
}

internal fun buildMonthSpans(columns: List<ContributionWeekColumnUi>): List<MonthSpanUi> {
  if (columns.isEmpty()) return emptyList()
  val spans = mutableListOf<MonthSpanUi>()
  columns.forEach { col ->
    val extra = if (col.isSeasonCutoff) 1 else 0
    if (col.monthLabel.isNotEmpty() || spans.isEmpty()) {
      spans += MonthSpanUi(
        label = col.monthLabel,
        columnCount = 1,
        cutoffCount = extra,
        startsWithCutoff = col.isSeasonCutoff,
      )
    } else {
      val last = spans.last()
      spans[spans.lastIndex] = last.copy(
        columnCount = last.columnCount + 1,
        cutoffCount = last.cutoffCount + extra,
      )
    }
  }
  return spans
}

internal fun resolveContributionDayAtOffset(
  offset: Offset,
  columns: List<ContributionWeekColumnUi>,
  density: Density,
): ContributionDayUi? {
  if (columns.isEmpty() || offset.x < 0f || offset.y < 0f) return null
  val cellPx = with(density) { CONTRIB_CELL_SIZE_DP.dp.toPx() }
  val cellGapPx = with(density) { CONTRIB_CELL_GAP_DP.dp.toPx() }
  val colGapPx = with(density) { CONTRIB_COL_GAP_DP.dp.toPx() }
  val cutoffPx = with(density) { CONTRIB_CUTOFF_EXTRA_DP.dp.toPx() }

  val rowIdx = (offset.y / (cellPx + cellGapPx)).toInt().coerceIn(0, CONTRIB_MAX_ROWS - 1)
  var cursorX = 0f
  columns.forEachIndexed { idx, col ->
    if (idx > 0) cursorX += colGapPx
    if (col.isSeasonCutoff) cursorX += cutoffPx
    val colEnd = cursorX + cellPx
    if (offset.x <= colEnd + colGapPx * 0.5f) {
      val cell = col.cells.getOrNull(rowIdx) ?: col.cells.lastOrNull()
      return cell?.takeUnless { it.isFuture }?.day
    }
    cursorX = colEnd
  }
  val lastCell = columns.last().cells.getOrNull(rowIdx) ?: columns.last().cells.lastOrNull()
  return lastCell?.takeUnless { it.isFuture }?.day
}
