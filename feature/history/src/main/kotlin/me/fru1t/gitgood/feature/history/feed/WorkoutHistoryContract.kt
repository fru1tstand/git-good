package me.fru1t.gitgood.feature.history.feed

import androidx.compose.runtime.Immutable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import me.fru1t.gitgood.core.contracts.common.PageCursor
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.ContributionDayUi
import me.fru1t.gitgood.core.ui.components.MuscleSetCount

/** Display mode tabs for Workout History (`View 21`). */
enum class HistoryViewMode {
  FEED,
  CALENDAR,
  GRAPH,
}

/** Named filter option surfaced in Rotation / Exercise filter selectors. */
@Immutable
data class FilterOptionUi(
  val id: String,
  val label: String,
)

/** Active filter criteria in Workout History (`View 21`). */
@Immutable
data class HistoryFilterState(
  val branchId: String? = null,
  val branchName: String? = null,
  val muscleId: MajorMuscleGroup? = null,
  val exerciseId: String? = null,
  val exerciseName: String? = null,
  val originType: OriginType? = null,
  val recoveryMode: EffectiveRecoveryMode? = null,
  val fromLocalDate: LocalDate? = null,
  val toLocalDate: LocalDate? = null,
  val searchQuery: String = "",
  val onlyWithPrs: Boolean = false,
) {
  val hasActiveFilters: Boolean
    get() = branchId != null ||
      muscleId != null ||
      exerciseId != null ||
      originType != null ||
      recoveryMode != null ||
      fromLocalDate != null ||
      toLocalDate != null ||
      searchQuery.isNotBlank() ||
      onlyWithPrs
}

/** Display model for one reverse-chronological Commit row in Feed mode. */
@Immutable
data class CommitRowUi(
  val commitId: String,
  val localDate: LocalDate,
  val title: String,
  val dateLabel: String,
  val subtitleLine: String,
  val zoneLabel: String,
  val segmentCount: Int,
  val originSummary: String,
  val branchName: String? = null,
  val muscleSetCounts: List<MuscleSetCount> = emptyList(),
  val prMuscles: Set<MajorMuscleGroup> = emptySet(),
  val completedSetsCount: Int,
  val workingSetsCount: Int = completedSetsCount,
  val totalXpAwarded: Int,
  val xpLabel: String = formatSignedXp(totalXpAwarded),
  val prCount: Int = 0,
  val capacityHighCount: Int = 0,
  val sentiment: WorkoutSentiment? = null,
  val recoveryModeTags: List<EffectiveRecoveryMode> = emptyList(),
  val hasPendingLootbox: Boolean = false,
)

/** Display cell for a single day inside the vertical Calendar grid. */
@Immutable
data class CalendarDayCellUi(
  val date: LocalDate,
  val dayOfMonth: Int,
  val commitCount: Int = 0,
  val commitIds: List<String> = emptyList(),
  val totalXpAwarded: Int = 0,
  val completedSetsCount: Int = 0,
  val workingSetsCount: Int = 0,
  val recoveryModes: List<EffectiveRecoveryMode> = emptyList(),
  val isToday: Boolean = false,
  val isFuture: Boolean = false,
  val isSelectedFilterDate: Boolean = false,
)

/** Monthly calendar section with descending weeks and null out-of-month spacers. */
@Immutable
data class CalendarMonthUi(
  val yearMonth: YearMonth,
  val monthYearLabel: String,
  val weeks: List<List<CalendarDayCellUi?>>,
)

/** Dialog state when tapping a Calendar/Graph day with 0 or >1 commits. */
@Immutable
data class DayCommitPickerState(
  val date: LocalDate,
  val commits: List<CommitRowUi>,
)

/** Success payload rendered by [WorkoutHistoryScreen]. */
@Immutable
data class WorkoutHistoryContent(
  val pickerMode: Boolean = false,
  val viewMode: HistoryViewMode = HistoryViewMode.FEED,
  val filter: HistoryFilterState = HistoryFilterState(),
  val commits: List<CommitRowUi> = emptyList(),
  val hasMore: Boolean = false,
  val isLoadingMore: Boolean = false,
  val nextCursor: PageCursor? = null,
  val branchOptions: List<FilterOptionUi> = emptyList(),
  val exerciseOptions: List<FilterOptionUi> = emptyList(),
  val todayDate: LocalDate,
  val weekStartDay: DayOfWeek = DayOfWeek.MONDAY,
  val calendarMonths: List<CalendarMonthUi> = emptyList(),
  val contributionDays: List<ContributionDayUi> = emptyList(),
  val dayPicker: DayCommitPickerState? = null,
  val actionError: String? = null,
)

/** Top-level UI state for [WorkoutHistoryScreen] (`View 21`). */
@Immutable
data class WorkoutHistoryUiState(
  val pickerMode: Boolean = false,
  val viewMode: HistoryViewMode = HistoryViewMode.FEED,
  val filter: HistoryFilterState = HistoryFilterState(),
  val branchOptions: List<FilterOptionUi> = emptyList(),
  val exerciseOptions: List<FilterOptionUi> = emptyList(),
  val loadState: UiLoadState<WorkoutHistoryContent> = UiLoadState.Loading,
)

/** User intents handled by [WorkoutHistoryViewModel]. */
sealed interface WorkoutHistoryUiEvent {
  data object Refresh : WorkoutHistoryUiEvent
  data object RetryLoad : WorkoutHistoryUiEvent
  data class SelectViewMode(val mode: HistoryViewMode) : WorkoutHistoryUiEvent
  data object LoadMore : WorkoutHistoryUiEvent
  data class SearchQueryChanged(val query: String) : WorkoutHistoryUiEvent
  data object TogglePrsOnly : WorkoutHistoryUiEvent
  data class SelectBranchFilter(val branchId: String?) : WorkoutHistoryUiEvent
  data class SelectMuscleFilter(val muscleId: MajorMuscleGroup?) : WorkoutHistoryUiEvent
  data class SelectExerciseFilter(val exerciseId: String?) : WorkoutHistoryUiEvent
  data class SelectOriginFilter(val originType: OriginType?) : WorkoutHistoryUiEvent
  data class SelectRecoveryFilter(val mode: EffectiveRecoveryMode?) : WorkoutHistoryUiEvent
  data class FilterByDate(val date: LocalDate) : WorkoutHistoryUiEvent
  data object ClearDateFilter : WorkoutHistoryUiEvent
  data object ClearAllFilters : WorkoutHistoryUiEvent
  data class CalendarDayClicked(val date: LocalDate) : WorkoutHistoryUiEvent
  data object DismissDayPicker : WorkoutHistoryUiEvent
  data class CommitClicked(val commitId: String) : WorkoutHistoryUiEvent
  data object LogPastWorkoutClicked : WorkoutHistoryUiEvent
  data class LogPastWorkoutForDate(val date: LocalDate) : WorkoutHistoryUiEvent
  data object ImportFitNotesClicked : WorkoutHistoryUiEvent
  data object PastRewindsClicked : WorkoutHistoryUiEvent
  data class GraphSeasonClicked(val seasonId: String) : WorkoutHistoryUiEvent
  data object CloseClicked : WorkoutHistoryUiEvent
  data object DismissActionError : WorkoutHistoryUiEvent
}

/** One-shot navigation or modal-result effects emitted by [WorkoutHistoryViewModel]. */
sealed interface WorkoutHistoryUiEffect {
  data class Navigate(val route: NavRoute) : WorkoutHistoryUiEffect
  data class ReturnPickedCommitId(val commitId: String) : WorkoutHistoryUiEffect
  data object NavigateBack : WorkoutHistoryUiEffect
}
