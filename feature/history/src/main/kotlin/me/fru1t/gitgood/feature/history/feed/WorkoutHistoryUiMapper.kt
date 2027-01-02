package me.fru1t.gitgood.feature.history.feed

import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitFilter
import me.fru1t.gitgood.core.contracts.history.CommitSummaryRow
import me.fru1t.gitgood.core.contracts.history.DailyProjection
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.ui.components.MuscleSetCount
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.formatWorkoutFallbackTitle

internal fun formatSignedXp(xp: Int): String {
  val formatted = NumberFormat.getIntegerInstance(Locale.US).format(xp)
  return if (xp > 0) "+$formatted XP" else "$formatted XP"
}

/** Pure mapping and calendar-grid construction helpers for `View 21`. */
internal object WorkoutHistoryUiMapper {

  private val displayDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
  private val monthYearFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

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
      (row.templateName?.lowercase()?.contains(q) == true) ||
      (row.aiPrompt?.lowercase()?.contains(q) == true) ||
      row.localDate.toString().contains(q) ||
      row.targetedMuscleIds.any { it.name.lowercase().contains(q) } ||
      row.workingSetsByMuscle.keys.any { it.name.lowercase().contains(q) }
  }

  fun toCommitRowUi(row: CommitSummaryRow): CommitRowUi {
    val muscleCounts = row.workingSetsByMuscle.entries
      .filter { it.value > 0 }
      .sortedWith(compareByDescending<Map.Entry<MajorMuscleGroup, Int>> { it.value }.thenBy { it.key.ordinal })
      .map { MuscleSetCount(muscle = it.key, setCount = it.value) }
    val primaryMuscles = if (muscleCounts.isNotEmpty()) muscleCounts.map { it.muscle } else row.targetedMuscleIds
    val dateLabel = displayDateFormatter.format(row.localDate)
    val workingTotal = row.workingSetsByMuscle.values.sum().takeIf { it > 0 } ?: row.completedSetsCount
    return CommitRowUi(
      commitId = row.commitId,
      localDate = row.localDate,
      title = formatWorkoutFallbackTitle(row.templateName, row.aiPrompt, primaryMuscles),
      dateLabel = dateLabel,
      subtitleLine = formatSubtitleLine(dateLabel, row.branchName, workingTotal, row.segmentCount),
      zoneLabel = formatZoneLabel(row.ianaZoneId, row.utcOffsetMinutes),
      segmentCount = row.segmentCount,
      originSummary = row.originSummary.ifBlank { "Workout" },
      branchName = row.branchName,
      muscleSetCounts = muscleCounts,
      prMuscles = row.prMuscles,
      completedSetsCount = row.completedSetsCount,
      workingSetsCount = workingTotal,
      totalXpAwarded = row.totalXpAwarded,
      xpLabel = formatSignedXp(row.totalXpAwarded),
      prCount = row.prCount,
      capacityHighCount = row.capacityHighCount,
      sentiment = row.overallSentiment,
      recoveryModeTags = row.recoveryModeTags,
      hasPendingLootbox = row.hasPendingLootbox,
    )
  }

  fun toCommitRowUi(
    agg: CommitAggregate,
    xpAwarded: Int,
    branchName: String?,
    recoveryModes: List<EffectiveRecoveryMode>,
    templateName: String? = null,
    exercisePrimaryMuscles: Map<String, MajorMuscleGroup> = emptyMap(),
  ): CommitRowUi {
    val orderedSegments = agg.segments.sortedBy { it.segment.segmentIndex }
    val allExercises = orderedSegments.flatMap { it.sections }.flatMap { it.exercises }
    val allSets = allExercises.flatMap { it.sets }
    val workingByMuscle = LinkedHashMap<MajorMuscleGroup, Int>()
    val prMuscles = LinkedHashSet<MajorMuscleGroup>()
    for (exAgg in allExercises) {
      val muscle = exercisePrimaryMuscles[exAgg.exercise.exerciseId] ?: continue
      for (set in exAgg.sets) {
        if (set.attributes.isWorkingSet) workingByMuscle[muscle] = (workingByMuscle[muscle] ?: 0) + 1
        if (set.prFlags.hasAnyPr) prMuscles.add(muscle)
      }
    }
    val frozenMuscles = orderedSegments
      .flatMap { it.segment.frozenLoads?.muscleLoads.orEmpty() }
      .filter { it.sessionLoad > 0.0 }
      .sortedByDescending { it.sessionLoad }
      .map { it.muscleId }
      .distinct()
    val muscleCounts = workingByMuscle.entries
      .filter { it.value > 0 }
      .sortedWith(compareByDescending<Map.Entry<MajorMuscleGroup, Int>> { it.value }.thenBy { it.key.ordinal })
      .map { MuscleSetCount(muscle = it.key, setCount = it.value) }
    val primaryMuscles = if (muscleCounts.isNotEmpty()) muscleCounts.map { it.muscle } else frozenMuscles
    val workingTotal = allSets.count { it.attributes.isWorkingSet }.takeIf { it > 0 } ?: allSets.size
    val dateLabel = displayDateFormatter.format(agg.commit.localDate)
    val capHighCount = orderedSegments.sumOf { seg ->
      seg.segment.frozenLoads?.muscleLoads?.count { it.isCapacityHigh } ?: 0
    }
    return CommitRowUi(
      commitId = agg.commit.id,
      localDate = agg.commit.localDate,
      title = formatWorkoutFallbackTitle(templateName, aiPrompt = null, primaryMuscles = primaryMuscles),
      dateLabel = dateLabel,
      subtitleLine = formatSubtitleLine(dateLabel, branchName, workingTotal, orderedSegments.size),
      zoneLabel = formatZoneLabel(agg.commit.ianaZoneId, agg.commit.utcOffsetMinutes),
      segmentCount = orderedSegments.size,
      originSummary = orderedSegments.joinToString(" + ") { it.segment.originType.name }.ifBlank { "Workout" },
      branchName = branchName,
      muscleSetCounts = muscleCounts,
      prMuscles = prMuscles,
      completedSetsCount = allSets.size,
      workingSetsCount = workingTotal,
      totalXpAwarded = xpAwarded,
      xpLabel = formatSignedXp(xpAwarded),
      prCount = allSets.count { it.prFlags.hasAnyPr },
      capacityHighCount = capHighCount,
      sentiment = orderedSegments.lastOrNull()?.segment?.overallSentiment,
      recoveryModeTags = recoveryModes,
      hasPendingLootbox = orderedSegments.any {
        it.segment.finalizationStatus == FinalizationStatus.FINALIZED && !it.segment.lootboxOpened
      },
    )
  }

  fun buildCalendarMonths(
    earliestDate: LocalDate?,
    today: LocalDate,
    projections: List<DailyProjection>,
    recoveryWindows: List<RecoveryWindow>,
    weekStartDay: DayOfWeek,
    selectedFilterDate: LocalDate?,
  ): List<CalendarMonthUi> {
    val projectionByDate = projections.associateBy { it.localDate }
    val endMonth = YearMonth.from(today)
    val startMonth = YearMonth.from(minOf(earliestDate ?: today, today))
    val weekdays = orderedWeekdays(weekStartDay)

    val months = mutableListOf<CalendarMonthUi>()
    var cursorMonth = endMonth
    while (!cursorMonth.isBefore(startMonth)) {
      val leadingBlanks = weekdays.indexOf(cursorMonth.atDay(1).dayOfWeek).coerceAtLeast(0)
      val slots = ArrayList<CalendarDayCellUi?>(42)
      repeat(leadingBlanks) { slots.add(null) }
      for (dayOfMonth in 1..cursorMonth.lengthOfMonth()) {
        val date = cursorMonth.atDay(dayOfMonth)
        val proj = projectionByDate[date]
        val windowModes = recoveryWindows.filter { it.isActiveOn(date) }.map { EffectiveRecoveryMode.fromWindowType(it.type) }
        slots.add(
          CalendarDayCellUi(
            date = date,
            dayOfMonth = dayOfMonth,
            commitCount = proj?.commitCount ?: 0,
            commitIds = proj?.commitIds.orEmpty(),
            totalXpAwarded = proj?.totalXpAwarded ?: 0,
            completedSetsCount = proj?.completedSetsCount ?: 0,
            workingSetsCount = proj?.workingSetsCount ?: 0,
            recoveryModes = ((proj?.activeRecoveryModes.orEmpty()) + windowModes).distinct(),
            isToday = date == today,
            isFuture = date.isAfter(today),
            isSelectedFilterDate = date == selectedFilterDate,
          ),
        )
      }
      while (slots.size % 7 != 0) slots.add(null)
      months.add(CalendarMonthUi(cursorMonth, monthYearFormatter.format(cursorMonth), slots.chunked(7)))
      cursorMonth = cursorMonth.minusMonths(1)
    }
    return months
  }

  fun orderedWeekdays(weekStartDay: DayOfWeek): List<DayOfWeek> =
    (0 until 7).map { offset -> DayOfWeek.of(((weekStartDay.value - 1 + offset) % 7) + 1) }

  fun formatWeekdayShort(day: DayOfWeek): String = when (day) {
    DayOfWeek.MONDAY -> "Mon"
    DayOfWeek.TUESDAY -> "Tue"
    DayOfWeek.WEDNESDAY -> "Wed"
    DayOfWeek.THURSDAY -> "Thu"
    DayOfWeek.FRIDAY -> "Fri"
    DayOfWeek.SATURDAY -> "Sat"
    DayOfWeek.SUNDAY -> "Sun"
  }

  fun formatMuscleLabel(muscle: MajorMuscleGroup): String = muscle.displayName

  private fun formatSubtitleLine(
    dateLabel: String,
    branchName: String?,
    setsCount: Int,
    segmentCount: Int,
  ): String {
    val setsPart = if (setsCount == 1) "1 set" else "$setsCount sets"
    return listOfNotNull(
      dateLabel,
      branchName?.trim()?.takeIf { it.isNotEmpty() },
      setsPart,
      if (segmentCount > 1) "$segmentCount workouts" else null,
    ).joinToString(" · ")
  }

  private fun formatZoneLabel(zoneId: String, offsetMinutes: Int): String {
    val sign = if (offsetMinutes >= 0) "+" else "-"
    val absMin = kotlin.math.abs(offsetMinutes)
    val hours = absMin / 60
    val mins = absMin % 60
    val offsetStr = if (mins == 0) "UTC$sign$hours" else "UTC$sign$hours:%02d".format(mins)
    return "$zoneId ($offsetStr)"
  }
}
