package me.fru1t.gitgood.feature.history.feed

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.toRoute
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.common.PageCursor
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.history.DailyProjection
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.ContributionDayUi
import me.fru1t.gitgood.feature.history.feed.WorkoutHistoryUiMapper.matchesClientFilter
import me.fru1t.gitgood.feature.history.feed.WorkoutHistoryUiMapper.toCommitFilter
import me.fru1t.gitgood.feature.history.feed.WorkoutHistoryUiMapper.toCommitRowUi

internal data class HistoryRouteArgs(
  val pickerMode: Boolean,
  val filterLocalDate: String?,
)

internal fun extractHistoryRouteArgs(savedStateHandle: SavedStateHandle): HistoryRouteArgs {
  val route = runCatching { savedStateHandle.toRoute<NavRoute.WorkoutHistory>() }.getOrNull()
  val pickerMode = savedStateHandle.get<Boolean>("pickerMode") ?: route?.pickerMode ?: false
  val filterLocalDate = savedStateHandle.get<String>("filterLocalDate") ?: route?.filterLocalDate
  return HistoryRouteArgs(pickerMode = pickerMode, filterLocalDate = filterLocalDate)
}

internal suspend fun fetchMatchingCommitPages(
  commitStore: CommitStore,
  filter: HistoryFilterState,
  startCursor: PageCursor?,
  pageSize: Int = 30,
  maxClientFilterPages: Int = 20,
): Triple<List<CommitRowUi>, PageCursor?, Boolean> {
  val commitFilter = filter.toCommitFilter()
  val hasClientFilter = filter.searchQuery.isNotBlank() || filter.onlyWithPrs
  val collected = mutableListOf<CommitRowUi>()
  var cursor = startCursor
  var hasMorePages: Boolean
  var iterations = 0
  do {
    val page = commitStore.getCommitsPage(filter = commitFilter, cursor = cursor, limit = pageSize)
    val matched = if (hasClientFilter) page.items.filter { matchesClientFilter(it, filter) } else page.items
    collected += matched.map(::toCommitRowUi)
    cursor = page.nextCursor
    hasMorePages = page.hasMore
    iterations++
  } while (hasClientFilter && collected.isEmpty() && hasMorePages && cursor != null && iterations < maxClientFilterPages)
  return Triple(collected, cursor, hasMorePages)
}

internal suspend fun loadDayPickerRows(
  date: LocalDate,
  commitStore: CommitStore,
  ledgerStore: LedgerStore,
  branchTemplateStore: BranchTemplateStore,
  exerciseStore: ExerciseStore,
  branchOptions: List<FilterOptionUi>,
  recoveryWindows: List<RecoveryWindow>,
): DayCommitPickerState {
  val commits = commitStore.getCommitsByDate(date)
  val branchesById = branchOptions.associate { it.id to it.label }
  val templateNamesById = mutableMapOf<String, String?>()
  val primaryMusclesByExId = mutableMapOf<String, MajorMuscleGroup>()

  for (agg in commits) {
    for (seg in agg.segments) {
      val tplId = seg.segment.workoutTemplateId
      if (tplId != null && tplId !in templateNamesById) {
        templateNamesById[tplId] = branchTemplateStore.getTemplate(tplId)?.template?.name
      }
      for (sec in seg.sections) {
        for (ex in sec.exercises) {
          val exId = ex.exercise.exerciseId
          if (exId !in primaryMusclesByExId) {
            val detail = exerciseStore.getExerciseWithVersions(exId)
            val ratios = detail?.activeVersion?.majorSubregionRatios
            val primary = ratios?.primaryMuscleOrNull()
              ?: ratios?.majorWeights?.maxByOrNull { it.value }?.key
            if (primary != null) primaryMusclesByExId[exId] = primary
          }
        }
      }
    }
  }

  val rows = commits.map { agg ->
    val xp = ledgerStore.getEntriesForCommit(agg.commit.id).sumOf { it.xpDelta }
    val branchName = agg.segments.firstNotNullOfOrNull { it.segment.branchId }?.let { branchesById[it] }
    val templateName = agg.segments.firstNotNullOfOrNull { it.segment.workoutTemplateId }?.let { templateNamesById[it] }
    val modes = recoveryWindows.filter { it.isActiveOn(agg.commit.localDate) }.map { EffectiveRecoveryMode.fromWindowType(it.type) }.distinct()
    toCommitRowUi(agg, xp, branchName, modes, templateName, primaryMusclesByExId)
  }
  return DayCommitPickerState(date = date, commits = rows)
}

internal fun buildContributionDays(
  earliestDate: LocalDate?,
  today: LocalDate,
  projections: List<DailyProjection>,
  recoveryWindows: List<RecoveryWindow>,
): List<ContributionDayUi> {
  val projectionByDate = projections.associateBy { it.localDate }
  val activeDates = sortedSetOf<LocalDate>().apply { addAll(projectionByDate.keys) }
  val rangeStart = earliestDate?.let { minOf(it, today) } ?: today
  for (window in recoveryWindows) {
    val start = maxOf(window.startLocalDate, rangeStart)
    val end = minOf(window.endLocalDate ?: today, today)
    var d = start
    while (!d.isAfter(end)) {
      activeDates.add(d)
      d = d.plusDays(1)
    }
  }
  return activeDates
    .filter { !it.isAfter(today) }
    .map { date ->
      val proj = projectionByDate[date]
      val windowModes = recoveryWindows.filter { it.isActiveOn(date) }.map { EffectiveRecoveryMode.fromWindowType(it.type) }
      ContributionDayUi(
        localDate = date,
        commitCount = proj?.commitCount ?: 0,
        xpAwarded = proj?.totalXpAwarded ?: 0,
        recoveryModes = ((proj?.activeRecoveryModes.orEmpty()) + windowModes).distinct(),
      )
    }
}

internal fun resolveHistoryLoadState(
  viewMode: HistoryViewMode,
  feedError: String?,
  isLoadingFeed: Boolean,
  feedEmpty: Boolean,
  filter: HistoryFilterState,
  pickerMode: Boolean,
  content: WorkoutHistoryContent,
): UiLoadState<WorkoutHistoryContent> = when {
  feedError != null && viewMode == HistoryViewMode.FEED ->
    UiLoadState.Error(feedError, "Retry")
  isLoadingFeed && viewMode == HistoryViewMode.FEED -> UiLoadState.Loading
  feedEmpty && viewMode == HistoryViewMode.FEED -> if (filter.hasActiveFilters) {
    UiLoadState.Empty("No workouts match your current filters.", "Clear Filters")
  } else {
    UiLoadState.Empty(
      "No workouts logged yet. Log a past workout or import from FitNotes.",
      if (pickerMode) null else "+ Log Past Workout",
    )
  }
  else -> UiLoadState.Success(content)
}

internal fun parseOptionalLocalDate(raw: String?): LocalDate? =
  raw?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
