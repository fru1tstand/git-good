package me.fru1t.gitgood.feature.history.feed

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.common.PageCursor
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.datalab.RunLazyCatchUpUseCase
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.history.DailyProjection
import me.fru1t.gitgood.core.contracts.library.CatalogFilter
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.ui.UiLoadState

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WorkoutHistoryViewModel @Inject constructor(
  private val commitStore: CommitStore,
  private val branchTemplateStore: BranchTemplateStore,
  private val exerciseStore: ExerciseStore,
  private val recoveryStore: RecoveryStore,
  private val ledgerStore: LedgerStore,
  private val preferencesStore: PreferencesStore,
  private val runLazyCatchUpUseCase: RunLazyCatchUpUseCase,
  clockProvider: ClockProvider,
  private val dispatchers: DispatcherProvider,
  savedStateHandle: SavedStateHandle,
) : ViewModel() {

  private val routeArgs = extractHistoryRouteArgs(savedStateHandle)
  private val pickerMode: Boolean = routeArgs.pickerMode
  private val initialFilterDate = parseOptionalLocalDate(routeArgs.filterLocalDate)
  private val initialYearMonth: YearMonth = initialFilterDate?.let { YearMonth.from(it) }
    ?: YearMonth.from(clockProvider.currentLocalDate())

  private val filterState = MutableStateFlow(
    HistoryFilterState(fromLocalDate = initialFilterDate, toLocalDate = initialFilterDate),
  )
  private val viewModeFlow = MutableStateFlow(HistoryViewMode.FEED)
  private val activeYearMonthFlow = MutableStateFlow(initialYearMonth)

  private val _uiState = MutableStateFlow(
    WorkoutHistoryUiState(pickerMode = pickerMode, filter = filterState.value, loadState = UiLoadState.Loading),
  )
  val uiState: StateFlow<WorkoutHistoryUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<WorkoutHistoryUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<WorkoutHistoryUiEffect> = _effects.asSharedFlow()

  private var feedRows: List<CommitRowUi> = emptyList()
  private var nextCursor: PageCursor? = null
  private var hasMore: Boolean = false
  private var isLoadingFeed: Boolean = true
  private var isLoadingMore: Boolean = false
  private var feedError: String? = null
  private var actionError: String? = null
  private var branchOptions: List<FilterOptionUi> = emptyList()
  private var exerciseOptions: List<FilterOptionUi> = emptyList()
  private var calendarProjections: List<DailyProjection> = emptyList()
  private var recoveryWindows: List<RecoveryWindow> = emptyList()
  private var weekStartDay: DayOfWeek = DayOfWeek.MONDAY
  private var dayPicker: DayCommitPickerState? = null
  private var catchUpExecuted = false
  private var feedJob: Job? = null
  private var searchDebounceJob: Job? = null

  init {
    observeFilterOptions()
    observeCalendarStreams()
    reloadFeed(runCatchUp = true)
  }

  fun onEvent(event: WorkoutHistoryUiEvent) {
    when (event) {
      WorkoutHistoryUiEvent.Refresh -> reloadFeed(runCatchUp = true)
      WorkoutHistoryUiEvent.RetryLoad -> reloadFeed(runCatchUp = !catchUpExecuted)
      is WorkoutHistoryUiEvent.SelectViewMode -> { viewModeFlow.value = event.mode; publishState() }
      WorkoutHistoryUiEvent.LoadMore -> loadNextPage()
      is WorkoutHistoryUiEvent.SearchQueryChanged -> onSearchQueryChanged(event.query)
      WorkoutHistoryUiEvent.TogglePrsOnly -> updateFilter { it.copy(onlyWithPrs = !it.onlyWithPrs) }
      is WorkoutHistoryUiEvent.SelectBranchFilter -> updateFilter {
        it.copy(branchId = event.branchId, branchName = branchOptions.firstOrNull { o -> o.id == event.branchId }?.label)
      }
      is WorkoutHistoryUiEvent.SelectMuscleFilter -> updateFilter { it.copy(muscleId = event.muscleId) }
      is WorkoutHistoryUiEvent.SelectExerciseFilter -> updateFilter {
        it.copy(exerciseId = event.exerciseId, exerciseName = exerciseOptions.firstOrNull { o -> o.id == event.exerciseId }?.label)
      }
      is WorkoutHistoryUiEvent.SelectOriginFilter -> updateFilter { it.copy(originType = event.originType) }
      is WorkoutHistoryUiEvent.SelectRecoveryFilter -> updateFilter { it.copy(recoveryMode = event.mode) }
      is WorkoutHistoryUiEvent.FilterByDate -> {
        activeYearMonthFlow.value = YearMonth.from(event.date)
        updateFilter { it.copy(fromLocalDate = event.date, toLocalDate = event.date) }
      }
      WorkoutHistoryUiEvent.ClearDateFilter -> updateFilter { it.copy(fromLocalDate = null, toLocalDate = null) }
      WorkoutHistoryUiEvent.ClearAllFilters -> {
        searchDebounceJob?.cancel()
        filterState.value = HistoryFilterState()
        reloadFeed(runCatchUp = false)
      }
      WorkoutHistoryUiEvent.PreviousMonth -> { activeYearMonthFlow.value = activeYearMonthFlow.value.minusMonths(1); publishState() }
      WorkoutHistoryUiEvent.NextMonth -> { activeYearMonthFlow.value = activeYearMonthFlow.value.plusMonths(1); publishState() }
      is WorkoutHistoryUiEvent.CalendarDayClicked -> handleCalendarDayClicked(event.cell)
      WorkoutHistoryUiEvent.DismissDayPicker -> { dayPicker = null; publishState() }
      is WorkoutHistoryUiEvent.CommitClicked -> handleCommitClicked(event.commitId)
      is WorkoutHistoryUiEvent.AmendCommitClicked -> _effects.tryEmit(
        WorkoutHistoryUiEffect.Navigate(NavRoute.CommitDetail(commitId = event.commitId, startInAmendMode = true)),
      )
      WorkoutHistoryUiEvent.LogPastWorkoutClicked -> _effects.tryEmit(
        WorkoutHistoryUiEffect.Navigate(NavRoute.RetroactiveLogger(filterState.value.fromLocalDate?.toString())),
      )
      is WorkoutHistoryUiEvent.LogPastWorkoutForDate -> {
        dayPicker = null; publishState()
        _effects.tryEmit(WorkoutHistoryUiEffect.Navigate(NavRoute.RetroactiveLogger(event.date.toString())))
      }
      WorkoutHistoryUiEvent.ImportFitNotesClicked -> _effects.tryEmit(WorkoutHistoryUiEffect.Navigate(NavRoute.FitNotesImportWizard))
      WorkoutHistoryUiEvent.RecoveryWindowsClicked -> _effects.tryEmit(WorkoutHistoryUiEffect.Navigate(NavRoute.RecoveryWindowManager()))
      WorkoutHistoryUiEvent.CloseClicked -> _effects.tryEmit(WorkoutHistoryUiEffect.NavigateBack)
      WorkoutHistoryUiEvent.DismissActionError -> { actionError = null; publishState() }
    }
  }

  private fun observeFilterOptions() {
    viewModelScope.launch(dispatchers.io) {
      combine(branchTemplateStore.observeBranches(), exerciseStore.observeCatalog(CatalogFilter())) { branches, exercises ->
        branches.map { FilterOptionUi(it.branch.id, it.branch.name) } to
          exercises.map { FilterOptionUi(it.exercise.uuid, it.exercise.canonicalName) }
      }.catch { }.flowOn(dispatchers.io).collect { (bOpts, eOpts) ->
        branchOptions = bOpts; exerciseOptions = eOpts; publishState()
      }
    }
  }

  private fun observeCalendarStreams() {
    viewModelScope.launch(dispatchers.io) {
      combine(
        activeYearMonthFlow.flatMapLatest { commitStore.observeCalendarMonth(it) },
        recoveryStore.observeAllWindows(),
        preferencesStore.observePreferences(),
      ) { projections, windows, prefs -> Triple(projections, windows, prefs.weekStartDay) }
        .catch { e ->
          if (e is CancellationException) throw e
          actionError = e.message ?: "Failed to observe calendar."; publishState()
        }
        .flowOn(dispatchers.io)
        .collect { (projections, windows, startDay) ->
          calendarProjections = projections; recoveryWindows = windows; weekStartDay = startDay; publishState()
        }
    }
  }

  private fun onSearchQueryChanged(query: String) {
    filterState.update { it.copy(searchQuery = query) }; publishState()
    searchDebounceJob?.cancel()
    searchDebounceJob = viewModelScope.launch(dispatchers.default) {
      delay(SEARCH_DEBOUNCE_MS); reloadFeed(runCatchUp = false)
    }
  }

  private fun updateFilter(transform: (HistoryFilterState) -> HistoryFilterState) {
    filterState.update(transform); reloadFeed(runCatchUp = false)
  }

  private fun reloadFeed(runCatchUp: Boolean) {
    feedJob?.cancel(); isLoadingFeed = true; feedError = null; publishState()
    feedJob = viewModelScope.launch(dispatchers.io) {
      try {
        if (runCatchUp) { runLazyCatchUpUseCase.runIfNeeded(); catchUpExecuted = true }
        val (rows, cursor, more) = fetchMatchingCommitPages(commitStore, filterState.value, null, PAGE_SIZE)
        feedRows = rows; nextCursor = cursor; hasMore = more; isLoadingFeed = false; feedError = null; publishState()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        isLoadingFeed = false; feedError = e.message ?: "Unable to load workout history."; publishState()
      }
    }
  }

  private fun loadNextPage() {
    val cursor = nextCursor ?: return
    if (!hasMore || isLoadingMore || isLoadingFeed) return
    isLoadingMore = true; publishState()
    viewModelScope.launch(dispatchers.io) {
      try {
        val (rows, next, more) = fetchMatchingCommitPages(commitStore, filterState.value, cursor, PAGE_SIZE)
        val existingIds = feedRows.mapTo(HashSet()) { it.commitId }
        feedRows = feedRows + rows.filter { it.commitId !in existingIds }
        nextCursor = next; hasMore = more; isLoadingMore = false; publishState()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        isLoadingMore = false; actionError = e.message ?: "Failed to load more commits."; publishState()
      }
    }
  }

  private fun handleCalendarDayClicked(cell: CalendarDayCellUi) {
    if (cell.commitIds.size == 1) { handleCommitClicked(cell.commitIds.first()); return }
    if (cell.commitIds.isEmpty()) {
      if (!pickerMode) { dayPicker = DayCommitPickerState(cell.date, emptyList()); publishState() }
      return
    }
    viewModelScope.launch(dispatchers.io) {
      dayPicker = loadDayPickerRows(cell.date, commitStore, ledgerStore, branchOptions, recoveryWindows)
      publishState()
    }
  }

  private fun handleCommitClicked(commitId: String) {
    dayPicker = null; publishState()
    if (pickerMode) {
      _effects.tryEmit(WorkoutHistoryUiEffect.ReturnPickedCommitId(commitId))
    } else {
      _effects.tryEmit(WorkoutHistoryUiEffect.Navigate(NavRoute.CommitDetail(commitId, startInAmendMode = false)))
    }
  }

  private fun publishState() {
    val filter = filterState.value; val viewMode = viewModeFlow.value; val yearMonth = activeYearMonthFlow.value
    val cells = WorkoutHistoryUiMapper.buildCalendarCells(
      yearMonth, calendarProjections, recoveryWindows, weekStartDay, filter.fromLocalDate?.takeIf { it == filter.toLocalDate },
    )
    val content = WorkoutHistoryContent(
      pickerMode = pickerMode, viewMode = viewMode, filter = filter, commits = feedRows, hasMore = hasMore,
      isLoadingMore = isLoadingMore, nextCursor = nextCursor, branchOptions = branchOptions, exerciseOptions = exerciseOptions,
      activeYearMonth = yearMonth, weekStartDay = weekStartDay, calendarCells = cells, dayPicker = dayPicker, actionError = actionError,
    )
    val loadState = when {
      feedError != null && viewMode == HistoryViewMode.FEED -> UiLoadState.Error(feedError ?: "Load failed", "Retry")
      isLoadingFeed && viewMode == HistoryViewMode.FEED -> UiLoadState.Loading
      feedRows.isEmpty() && viewMode == HistoryViewMode.FEED -> if (filter.hasActiveFilters) {
        UiLoadState.Empty("No workouts match your current filters.", "Clear Filters")
      } else {
        UiLoadState.Empty(
          "No workouts logged yet. Log a past workout or import from FitNotes.",
          if (pickerMode) null else "+ Log Past Workout",
        )
      }
      else -> UiLoadState.Success(content)
    }
    _uiState.value = WorkoutHistoryUiState(pickerMode, viewMode, filter, branchOptions, exerciseOptions, loadState)
  }

  companion object {
    const val PAGE_SIZE = 30
    private const val SEARCH_DEBOUNCE_MS = 100L
  }
}
