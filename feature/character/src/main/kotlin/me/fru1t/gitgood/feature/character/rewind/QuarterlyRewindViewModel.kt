package me.fru1t.gitgood.feature.character.rewind

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.character.ObserveCharacterUseCase
import me.fru1t.gitgood.core.contracts.character.QuarterlyRewindSummary
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.QuarterlyRewindSnapshot
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UiLoadState

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class QuarterlyRewindViewModel @Inject constructor(
  private val observeCharacterUseCase: ObserveCharacterUseCase,
  private val preferencesStore: PreferencesStore,
  savedStateHandle: SavedStateHandle,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val navArgs: NavRoute.QuarterlyRewind? =
    runCatching { savedStateHandle.toRoute<NavRoute.QuarterlyRewind>() }.getOrNull()

  private val requestedSeasonId: SeasonId? =
    (savedStateHandle.get<String>("seasonId") ?: navArgs?.seasonId)
      ?.takeIf { it.isNotBlank() }
      ?.let { raw -> runCatching { SeasonId.parse(raw) }.getOrNull() }

  private val selectedSeasonOverride = MutableStateFlow<SeasonId?>(requestedSeasonId)
  private val markedViewedSeasons = mutableSetOf<SeasonId>()

  private val _uiState = MutableStateFlow(QuarterlyRewindUiState())
  val uiState: StateFlow<QuarterlyRewindUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<QuarterlyRewindUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<QuarterlyRewindUiEffect> = _effects.asSharedFlow()

  private var observeJob: Job? = null

  init {
    startObserving()
  }

  fun onEvent(event: QuarterlyRewindUiEvent) {
    when (event) {
      is QuarterlyRewindUiEvent.SeasonSelected -> {
        selectedSeasonOverride.value = event.seasonId
      }

      QuarterlyRewindUiEvent.RetryObserve -> startObserving()

      QuarterlyRewindUiEvent.CloseClicked -> {
        _effects.tryEmit(QuarterlyRewindUiEffect.NavigateBack)
      }
    }
  }

  private fun startObserving() {
    observeJob?.cancel()
    _uiState.update { it.copy(loadState = UiLoadState.Loading) }
    observeJob = viewModelScope.launch(dispatchers.main) {
      combine(
        observeCharacterUseCase.observeRewindArchive(),
        selectedSeasonOverride,
      ) { archive, overrideSeason ->
        val sortedSeasons = archive
          .map { it.seasonId }
          .distinct()
          .sortedDescending()
        val targetSeason = overrideSeason ?: sortedSeasons.firstOrNull()
        Triple(archive, sortedSeasons, targetSeason)
      }
        .flatMapLatest { (archive, sortedSeasons, targetSeason) ->
          if (targetSeason == null) {
            flowOf(RewindObservation.NoArchive(archive, sortedSeasons))
          } else {
            combine(
              observeCharacterUseCase.observeRewind(targetSeason),
              preferencesStore.observePreferences(),
            ) { snapshot, prefs ->
              RewindObservation.Loaded(
                sortedSeasons = sortedSeasons,
                targetSeason = targetSeason,
                snapshot = snapshot,
                unitSystem = prefs.unitSystem,
              )
            }
          }
        }
        .flowOn(dispatchers.default)
        .catch { error ->
          _uiState.update {
            it.copy(
              loadState = UiLoadState.Error(
                message = error.message ?: "Unable to load Quarterly Rewind",
                retryLabel = "Retry",
              ),
            )
          }
        }
        .collect { obs ->
          when (obs) {
            is RewindObservation.NoArchive -> {
              _uiState.value = QuarterlyRewindUiState(
                availableSeasons = obs.sortedSeasons,
                selectedSeason = null,
                loadState = UiLoadState.Empty(
                  message = "No archived Quarterly Rewinds yet",
                ),
              )
            }

            is RewindObservation.Loaded -> {
              val snapshot = obs.snapshot
              if (snapshot == null) {
                val loadState = if (obs.sortedSeasons.isEmpty() && requestedSeasonId == null) {
                  UiLoadState.Empty(message = "No archived Quarterly Rewinds yet")
                } else {
                  UiLoadState.Error(
                    message = "Quarterly Rewind snapshot for ${obs.targetSeason.value} is unavailable.",
                    retryLabel = "Retry",
                  )
                }
                _uiState.value = QuarterlyRewindUiState(
                  availableSeasons = obs.sortedSeasons,
                  selectedSeason = obs.targetSeason,
                  loadState = loadState,
                )
              } else {
                if (markedViewedSeasons.add(snapshot.seasonId)) {
                  observeCharacterUseCase.markRewindViewed(snapshot.seasonId)
                }
                _uiState.value = QuarterlyRewindUiState(
                  availableSeasons = obs.sortedSeasons,
                  selectedSeason = snapshot.seasonId,
                  loadState = UiLoadState.Success(
                    QuarterlyRewindUiMapper.map(snapshot, obs.unitSystem),
                  ),
                )
              }
            }
          }
        }
    }
  }

  private sealed interface RewindObservation {
    data class NoArchive(
      val archive: List<QuarterlyRewindSummary>,
      val sortedSeasons: List<SeasonId>,
    ) : RewindObservation

    data class Loaded(
      val sortedSeasons: List<SeasonId>,
      val targetSeason: SeasonId,
      val snapshot: QuarterlyRewindSnapshot?,
      val unitSystem: UnitSystem,
    ) : RewindObservation
  }
}
