package me.fru1t.gitgood.feature.today.hub

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.character.ObserveCharacterUseCase
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.ObserveDataLabUseCase
import me.fru1t.gitgood.core.contracts.datalab.RunLazyCatchUpUseCase
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.contracts.nav.LibraryTab
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SubRegionCallerView
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.ObserveTodayHubUseCase
import me.fru1t.gitgood.core.contracts.workout.StartDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.model.DerivedDraftState
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.ContributionDayUi
import me.fru1t.gitgood.core.ui.components.WormholeTransitionKind

@HiltViewModel
class TodayHubViewModel @Inject constructor(
  private val runLazyCatchUpUseCase: RunLazyCatchUpUseCase,
  private val observeTodayHubUseCase: ObserveTodayHubUseCase,
  private val startDraftUseCase: StartDraftUseCase,
  private val observeDataLabUseCase: ObserveDataLabUseCase,
  private val observeCharacterUseCase: ObserveCharacterUseCase,
  private val preferencesStore: PreferencesStore,
  private val commitStore: CommitStore,
  private val timerServiceController: TimerServiceController,
  private val clockProvider: ClockProvider,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val _uiState = MutableStateFlow(TodayHubUiState())
  val uiState: StateFlow<TodayHubUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<TodayHubUiEffect>(extraBufferCapacity = 16)
  val effects: SharedFlow<TodayHubUiEffect> = _effects.asSharedFlow()

  private var observeJob: Job? = null
  private var nextBodyweightAwardId: Int = 0
  private var isLaunchingDirect: Boolean = false

  init {
    triggerLazyCatchUp()
    startObservingHub()
  }

  fun onEvent(event: TodayHubUiEvent) {
    when (event) {
      TodayHubUiEvent.OnForeground,
      TodayHubUiEvent.RetryCatchUp,
      -> triggerLazyCatchUp()
      TodayHubUiEvent.RetryObserve -> startObservingHub()
      TodayHubUiEvent.DismissActionError -> _uiState.update { it.copy(actionErrorMessage = null) }
      TodayHubUiEvent.PrimaryWorkoutActionClicked -> handlePrimaryWorkoutAction()
      TodayHubUiEvent.PendingLootboxClicked -> {
        val banner = currentContent()?.pendingLootbox ?: return
        emitNavigate(
          NavRoute.Debrief(banner.commitId, banner.segmentId, DebriefLaunchMode.PENDING_LOOTBOX),
        )
      }
      TodayHubUiEvent.QuarterlyRolloverClicked -> {
        val seasonId = currentContent()?.quarterlyRolloverSeasonId ?: return
        emitNavigate(NavRoute.QuarterlyRewind(seasonId = seasonId.value))
      }
      is TodayHubUiEvent.DismissQuarterlyRollover -> dismissQuarterlyRollover(event.seasonId)
      TodayHubUiEvent.ActiveBranchCardClicked -> emitNavigate(NavRoute.Library(LibraryTab.ROTATIONS))
      is TodayHubUiEvent.NextExpectedQuickLaunchClicked -> launchTemplateDirectly(event.templateId)
      TodayHubUiEvent.ManageRecoveryClicked -> emitNavigate(NavRoute.RecoveryWindowManager())
      is TodayHubUiEvent.InjuryCheckinClicked -> emitNavigate(NavRoute.RecoveryWindowManager(focusCheckinWindowId = event.windowId))
      TodayHubUiEvent.CharacterHeaderClicked -> emitNavigate(NavRoute.CharacterSheet)
      is TodayHubUiEvent.MuscleNodeClicked -> emitNavigate(NavRoute.SubRegionOverlay(event.muscleId, SubRegionCallerView.TODAY_HUB))
      TodayHubUiEvent.BodyweightCardClicked -> {
        currentContent()?.takeIf { !it.bodyweightCard.todayCheckinLogged }?.let { content ->
          _uiState.update { it.copy(heldBodyweightXpBaseline = TodayHubUiMapper.toXpBaseline(content.characterSummary)) }
        }
        emitNavigate(NavRoute.QuickBodyweightModal(null, BodyweightCallerContext.TODAY_HUB))
      }
      is TodayHubUiEvent.BodyweightCheckinXpReturned -> _uiState.update { current ->
        TodayHubUiMapper.applyBodyweightXpReturn(
          current = current,
          summary = currentContent()?.characterSummary,
          xpAwarded = event.xpAwarded,
          awardId = ++nextBodyweightAwardId,
        )
      }
      is TodayHubUiEvent.BodyweightXpAbsorbed -> _uiState.update { current ->
        if (current.pendingBodyweightXpAward?.awardId == event.awardId) {
          current.copy(pendingBodyweightXpAward = null, heldBodyweightXpBaseline = null)
        } else current
      }
      is TodayHubUiEvent.PinnedChartClicked -> emitNavigate(NavRoute.CustomChartBuilder(chartId = event.chartId))
      is TodayHubUiEvent.PinnedChartUnpinClicked -> unpinChart(event.chartId)
      is TodayHubUiEvent.PinnedChartMoveUpClicked -> reorderChart(event.chartId, delta = -1)
      is TodayHubUiEvent.PinnedChartMoveDownClicked -> reorderChart(event.chartId, delta = 1)
      is TodayHubUiEvent.ContributionDayClicked -> handleContributionDayClick(event.day)
      is TodayHubUiEvent.SpokeClicked -> emitNavigate(event.route)
    }
  }

  private fun triggerLazyCatchUp() {
    viewModelScope.launch(dispatchers.io) {
      when (val result = runLazyCatchUpUseCase.runIfNeeded()) {
        is AppResult.Ok -> {
          _uiState.update { it.copy(catchUpErrorMessage = null) }
        }

        is AppResult.Err -> {
          _uiState.update {
            it.copy(catchUpErrorMessage = TodayHubUiMapper.formatAppError(result.error))
          }
        }
      }
    }
  }

  private fun startObservingHub() {
    observeJob?.cancel()
    _uiState.update { it.copy(loadState = UiLoadState.Loading) }
    observeJob = viewModelScope.launch(dispatchers.main) {
      combine(
        observeTodayHubUseCase.observe(),
        preferencesStore.observePreferences(),
        timerServiceController.timerState,
      ) { snapshot, prefs, timer ->
        val content = TodayHubUiMapper.map(
          snapshot = snapshot,
          unitSystem = prefs.unitSystem,
          timerSnapshot = timer,
          todayDate = clockProvider.currentLocalDate(),
        )
        content to TodayHubUiMapper.isFirstLaunchEmpty(snapshot)
      }
        .flowOn(dispatchers.default)
        .catch { error ->
          _uiState.update {
            it.copy(
              loadState = UiLoadState.Error(
                message = error.message ?: "Unable to load Today Hub data.",
                retryLabel = "Retry",
              ),
            )
          }
        }
        .collect { (content, isEmpty) ->
          _uiState.update { current ->
            if (isEmpty) {
              current.copy(
                loadState = UiLoadState.Empty(
                  message = "No commits yet — ready for your first workout.",
                  actionLabel = "Start Workout",
                ),
                emptyContent = content,
              )
            } else {
              current.copy(
                loadState = UiLoadState.Success(content),
                emptyContent = null,
              )
            }
          }
        }
    }
  }

  private fun handlePrimaryWorkoutAction() {
    val action = currentContent()?.primaryAction ?: run {
      emitNavigate(NavRoute.TemplatePicker())
      return
    }
    when (action.derivedState) {
      DerivedDraftState.IDLE -> emitNavigate(NavRoute.TemplatePicker())
      DerivedDraftState.DRAFT,
      DerivedDraftState.ACTIVE,
      -> emitNavigate(NavRoute.ActiveWorkout)

      DerivedDraftState.PAUSED -> {
        timerServiceController.resumeFromHub()
        emitNavigate(NavRoute.ActiveWorkout)
      }

      DerivedDraftState.STALE -> {
        val draftId = action.draftId ?: return
        emitNavigate(NavRoute.StaleDraftModal(draftId = draftId))
      }
    }
  }

  private fun launchTemplateDirectly(templateId: String) {
    val content = currentContent() ?: return
    if (content.primaryAction.derivedState != DerivedDraftState.IDLE || isLaunchingDirect) return
    val branchId = content.activeBranch?.branchId
    isLaunchingDirect = true
    viewModelScope.launch(dispatchers.io) {
      when (
        val result = startDraftUseCase.start(
          source = LaunchSource.FromTemplate(templateId = templateId, branchId = branchId),
          effortSlider = EffortLevelSpec.DEFAULT,
        )
      ) {
        is AppResult.Ok -> {
          isLaunchingDirect = false
          emitNavigate(NavRoute.ActiveWorkout, wormholeKind = WormholeTransitionKind.START_WORKOUT)
        }
        is AppResult.Err -> {
          isLaunchingDirect = false
          _uiState.update {
            it.copy(actionErrorMessage = TodayHubUiMapper.formatAppError(result.error))
          }
        }
      }
    }
  }

  private fun dismissQuarterlyRollover(seasonId: SeasonId) {
    viewModelScope.launch(dispatchers.io) {
      observeCharacterUseCase.markRewindViewed(seasonId)
    }
  }

  private fun unpinChart(chartId: String) {
    viewModelScope.launch(dispatchers.io) {
      val result = observeDataLabUseCase.setChartPinned(chartId, pinned = false)
      if (result is AppResult.Err) {
        _uiState.update { it.copy(actionErrorMessage = TodayHubUiMapper.formatAppError(result.error)) }
      }
    }
  }

  private fun reorderChart(chartId: String, delta: Int) {
    val charts = currentContent()?.pinnedCharts ?: return
    val currentIndex = charts.indexOfFirst { it.chartId == chartId }
    val targetIndex = currentIndex + delta
    if (currentIndex < 0 || targetIndex !in charts.indices) return
    val mutable = charts.map { it.chartId }.toMutableList()
    mutable.add(targetIndex, mutable.removeAt(currentIndex))
    viewModelScope.launch(dispatchers.io) {
      val result = observeDataLabUseCase.reorderPinnedCharts(mutable)
      if (result is AppResult.Err) {
        _uiState.update { it.copy(actionErrorMessage = TodayHubUiMapper.formatAppError(result.error)) }
      }
    }
  }

  private fun handleContributionDayClick(day: ContributionDayUi) {
    if (day.commitCount == 1) {
      viewModelScope.launch(dispatchers.io) {
        val commits = commitStore.getCommitsByDate(day.localDate)
        val route = if (commits.size == 1) {
          NavRoute.CommitDetail(commitId = commits.first().commit.id)
        } else {
          NavRoute.WorkoutHistory(filterLocalDate = day.localDate.toString())
        }
        emitNavigate(route)
      }
    } else {
      emitNavigate(NavRoute.WorkoutHistory(filterLocalDate = day.localDate.toString()))
    }
  }

  private fun currentContent(): TodayHubContent? = when (val state = _uiState.value.loadState) {
    is UiLoadState.Success -> state.data
    is UiLoadState.Empty -> _uiState.value.emptyContent
    else -> null
  }

  private fun emitNavigate(
    route: NavRoute,
    wormholeKind: WormholeTransitionKind? = null,
  ) {
    _effects.tryEmit(TodayHubUiEffect.Navigate(route = route, wormholeKind = wormholeKind))
  }
}
