package me.fru1t.gitgood.feature.history.feed

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitFilter
import me.fru1t.gitgood.core.contracts.history.CommitSummaryRow
import me.fru1t.gitgood.core.contracts.history.DailyProjection
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindow

/** Pure mapping and calendar-grid construction helpers for `View 21`. */
internal object WorkoutHistoryUiMapper {

  private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

  fun HistoryFilterState.toCommitFilter(): CommitFilter = CommitFilter(
    muscleId = muscleId,
    exerciseId = exerciseId,
    branchId = branchId,
    originType = originType,
    recoveryMode = recoveryMode,
    fromLocalDate = fromLocalDate,
    toLocalDate = toLocalDate,
    includePendingDebrief = false,
  )

  fun matchesClientFilter(
    row: CommitSummaryRow,
    filter: HistoryFilterState,
  ): Boolean {
    if (filter.onlyWithPrs && row.prCount <= 0) return false
    val q = filter.searchQuery.trim().lowercase()
    if (q.isEmpty()) return true
    return row.originSummary.lowercase().contains(q) ||
      (row.branchName?.lowercase()?.contains(q) == true) ||
      row.localDate.toString().contains(q) ||
      row.targetedMuscleIds.any { it.name.lowercase().contains(q) }
  }

  fun toCommitRowUi(row: CommitSummaryRow): CommitRowUi = CommitRowUi(
    commitId = row.commitId,
    localDate = row.localDate,
    localDateLabel = row.localDate.format(dateFormatter),
    zoneLabel = formatZoneLabel(row.ianaZoneId, row.utcOffsetMinutes),
    segmentCount = row.segmentCount,
    originSummary = row.originSummary.ifBlank { "Workout" },
    branchName = row.branchName,
    muscleLabels = row.targetedMuscleIds.map { formatMuscleLabel(it) },
    completedSetsCount = row.completedSetsCount,
    totalXpAwarded = row.totalXpAwarded,
    prCount = row.prCount,
    capacityHighCount = row.capacityHighCount,
    sentiment = row.overallSentiment,
    recoveryModeTags = row.recoveryModeTags,
    hasPendingLootbox = row.hasPendingLootbox,
  )

  fun toCommitRowUi(
    agg: CommitAggregate,
    xpAwarded: Int,
    branchName: String?,
    recoveryModes: List<EffectiveRecoveryMode>,
  ): CommitRowUi {
    val allSets = agg.segments.flatMap { it.sections }.flatMap { it.exercises }.flatMap { it.sets }
    val muscles = agg.segments
      .flatMap { it.segment.frozenLoads?.muscleLoads.orEmpty() }
      .filter { it.sessionLoad > 0.0 }
      .map { it.muscleId }
      .distinct()
    val capHighCount = agg.segments.sumOf { seg ->
      seg.segment.frozenLoads?.muscleLoads?.count { it.isCapacityHigh } ?: 0
    }
    return CommitRowUi(
      commitId = agg.commit.id,
      localDate = agg.commit.localDate,
      localDateLabel = agg.commit.localDate.format(dateFormatter),
      zoneLabel = formatZoneLabel(agg.commit.ianaZoneId, agg.commit.utcOffsetMinutes),
      segmentCount = agg.segments.size,
      originSummary = agg.segments.joinToString(" + ") { it.segment.originType.name }.ifBlank { "Workout" },
      branchName = branchName,
      muscleLabels = muscles.map { formatMuscleLabel(it) },
      completedSetsCount = allSets.size,
      totalXpAwarded = xpAwarded,
      prCount = allSets.count { it.prFlags.hasAnyPr },
      capacityHighCount = capHighCount,
      sentiment = agg.segments.lastOrNull()?.segment?.overallSentiment,
      recoveryModeTags = recoveryModes,
      hasPendingLootbox = agg.segments.any {
        it.segment.finalizationStatus == FinalizationStatus.FINALIZED && !it.segment.lootboxOpened
      },
    )
  }

  fun buildCalendarCells(
    yearMonth: YearMonth,
    projections: List<DailyProjection>,
    recoveryWindows: List<RecoveryWindow>,
    weekStartDay: DayOfWeek,
    selectedFilterDate: LocalDate?,
  ): List<CalendarDayCellUi> {
    val projectionByDate = projections.associateBy { it.localDate }
    val firstOfMonth = yearMonth.atDay(1)
    val lastOfMonth = yearMonth.atEndOfMonth()
    val gridStart = firstOfMonth.with(TemporalAdjusters.previousOrSame(weekStartDay))
    val endDayOfWeek = DayOfWeek.of(((weekStartDay.value - 1 + 6) % 7) + 1)
    val gridEnd = lastOfMonth.with(TemporalAdjusters.nextOrSame(endDayOfWeek))

    val cells = mutableListOf<CalendarDayCellUi>()
    var cursor = gridStart
    while (!cursor.isAfter(gridEnd)) {
      val proj = projectionByDate[cursor]
      val windowModes = recoveryWindows
        .filter { it.isActiveOn(cursor) }
        .map { EffectiveRecoveryMode.fromWindowType(it.type) }
      val combinedModes = ((proj?.activeRecoveryModes.orEmpty()) + windowModes).distinct()
      cells += CalendarDayCellUi(
        date = cursor,
        dayOfMonth = cursor.dayOfMonth,
        inCurrentMonth = YearMonth.from(cursor) == yearMonth,
        commitCount = proj?.commitCount ?: 0,
        commitIds = proj?.commitIds.orEmpty(),
        totalXpAwarded = proj?.totalXpAwarded ?: 0,
        recoveryModes = combinedModes,
        isSelectedFilterDate = cursor == selectedFilterDate,
      )
      cursor = cursor.plusDays(1)
    }
    return cells
  }

  fun orderedWeekdays(weekStartDay: DayOfWeek): List<DayOfWeek> =
    (0 until 7).map { offset ->
      DayOfWeek.of(((weekStartDay.value - 1 + offset) % 7) + 1)
    }

  fun formatWeekdayShort(day: DayOfWeek): String = when (day) {
    DayOfWeek.MONDAY -> "Mon"
    DayOfWeek.TUESDAY -> "Tue"
    DayOfWeek.WEDNESDAY -> "Wed"
    DayOfWeek.THURSDAY -> "Thu"
    DayOfWeek.FRIDAY -> "Fri"
    DayOfWeek.SATURDAY -> "Sat"
    DayOfWeek.SUNDAY -> "Sun"
  }

  fun formatMuscleLabel(muscle: MajorMuscleGroup): String =
    muscle.name.lowercase().replaceFirstChar { it.uppercaseChar() }

  private fun formatZoneLabel(zoneId: String, offsetMinutes: Int): String {
    val sign = if (offsetMinutes >= 0) "+" else "-"
    val absMin = kotlin.math.abs(offsetMinutes)
    val hours = absMin / 60
    val mins = absMin % 60
    val offsetStr = if (mins == 0) "UTC$sign$hours" else "UTC$sign$hours:%02d".format(mins)
    return "$zoneId ($offsetStr)"
  }
}
