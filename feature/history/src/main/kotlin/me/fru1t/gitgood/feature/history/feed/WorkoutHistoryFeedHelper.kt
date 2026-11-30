package me.fru1t.gitgood.feature.history.feed

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.toRoute
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.common.PageCursor
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.RecoveryWindow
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
    val page = commitStore.getCommitsPage(
      filter = commitFilter,
      cursor = cursor,
      limit = pageSize,
    )
    val matched = if (hasClientFilter) {
      page.items.filter { matchesClientFilter(it, filter) }
    } else {
      page.items
    }
    collected += matched.map(::toCommitRowUi)
    cursor = page.nextCursor
    hasMorePages = page.hasMore
    iterations++
  } while (
    hasClientFilter &&
    collected.isEmpty() &&
    hasMorePages &&
    cursor != null &&
    iterations < maxClientFilterPages
  )
  return Triple(collected, cursor, hasMorePages)
}

internal suspend fun loadDayPickerRows(
  date: LocalDate,
  commitStore: CommitStore,
  ledgerStore: LedgerStore,
  branchOptions: List<FilterOptionUi>,
  recoveryWindows: List<RecoveryWindow>,
): DayCommitPickerState {
  val commits = commitStore.getCommitsByDate(date)
  val branchesById = branchOptions.associate { it.id to it.label }
  val rows = commits.map { agg ->
    val xp = ledgerStore.getEntriesForCommit(agg.commit.id).sumOf { it.xpDelta }
    val branchName = agg.segments.firstNotNullOfOrNull { it.segment.branchId }?.let { branchesById[it] }
    val modes = recoveryWindows
      .filter { it.isActiveOn(agg.commit.localDate) }
      .map { EffectiveRecoveryMode.fromWindowType(it.type) }
      .distinct()
    toCommitRowUi(agg, xp, branchName, modes)
  }
  return DayCommitPickerState(date = date, commits = rows)
}

internal fun parseOptionalLocalDate(raw: String?): LocalDate? =
  raw?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
