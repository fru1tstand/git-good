package me.fru1t.gitgood.feature.character.overlay

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.character.ObserveCharacterUseCase
import me.fru1t.gitgood.core.contracts.character.SubRegionComparison
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SubRegionCallerView
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.ui.UiLoadState

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SubRegionOverlayViewModel @Inject constructor(
  private val observeCharacterUseCase: ObserveCharacterUseCase,
  savedStateHandle: SavedStateHandle,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val navArgs: NavRoute.SubRegionOverlay? =
    runCatching { savedStateHandle.toRoute<NavRoute.SubRegionOverlay>() }.getOrNull()

  private val muscleId: MajorMuscleGroup =
    when (val raw = savedStateHandle.get<Any?>("muscleId")) {
      is MajorMuscleGroup -> raw
      is String -> runCatching { MajorMuscleGroup.valueOf(raw) }.getOrNull()
      else -> null
    } ?: navArgs?.muscleId ?: MajorMuscleGroup.CHEST

  private val callerView: SubRegionCallerView =
    when (val raw = savedStateHandle.get<Any?>("callerView")) {
      is SubRegionCallerView -> raw
      is String -> runCatching { SubRegionCallerView.valueOf(raw) }.getOrNull()
      else -> null
    } ?: navArgs?.callerView ?: SubRegionCallerView.CHARACTER_SHEET

  private val selectedWindowFlow = MutableStateFlow(SubRegionWindow.DAYS_42)

  private val _uiState = MutableStateFlow(
    SubRegionOverlayUiState(
      muscleId = muscleId,
      muscleLabel = formatLabel(muscleId.name),
      callerView = callerView,
      selectedWindow = SubRegionWindow.DAYS_42,
      loadState = UiLoadState.Loading,
    ),
  )
  val uiState: StateFlow<SubRegionOverlayUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<SubRegionOverlayUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<SubRegionOverlayUiEffect> = _effects.asSharedFlow()

  private var observeJob: Job? = null

  init {
    startObserving()
  }

  fun onEvent(event: SubRegionOverlayUiEvent) {
    when (event) {
      is SubRegionOverlayUiEvent.WindowSelected -> {
        if (selectedWindowFlow.value != event.window) {
          selectedWindowFlow.value = event.window
          _uiState.update { it.copy(selectedWindow = event.window) }
        }
      }

      SubRegionOverlayUiEvent.RetryObserve -> startObserving()

      SubRegionOverlayUiEvent.OpenMuscleDeepDiveClicked -> {
        _effects.tryEmit(
          SubRegionOverlayUiEffect.NavigateToDeepDive(
            NavRoute.MuscleDeepDive(muscleId = muscleId),
          ),
        )
      }

      SubRegionOverlayUiEvent.CloseClicked -> {
        _effects.tryEmit(SubRegionOverlayUiEffect.CloseToCaller(callerView))
      }
    }
  }

  private fun startObserving() {
    observeJob?.cancel()
    _uiState.update { it.copy(loadState = UiLoadState.Loading) }
    observeJob = viewModelScope.launch(dispatchers.main) {
      selectedWindowFlow
        .flatMapLatest { window ->
          observeCharacterUseCase.observeSubRegionOverlay(muscleId = muscleId, window = window)
        }
        .map { comparison -> mapComparison(comparison) }
        .flowOn(dispatchers.default)
        .catch { error ->
          _uiState.update {
            it.copy(
              loadState = UiLoadState.Error(
                message = error.message ?: "Unable to load sub-region balance",
                retryLabel = "Retry",
              ),
            )
          }
        }
        .collect { loadState ->
          _uiState.update { it.copy(loadState = loadState) }
        }
    }
  }

  private fun mapComparison(comparison: SubRegionComparison): UiLoadState<SubRegionOverlayContent> {
    if (comparison.rows.isEmpty()) {
      return UiLoadState.Empty(
        message = "No sub-region breakdown data for ${formatLabel(comparison.muscleId.name)} yet.",
      )
    }
    val rowItems = comparison.rows.map { row ->
      val isBonusOnly = row.targetShare <= 0.0
      val targetPct = (row.targetShare * 100.0)
      val actualPct = (row.actualShare * 100.0)
      val deltaPct = (row.deltaShare * 100.0)
      val sign = if (deltaPct >= 0.0) "+" else "-"
      SubRegionRowUi(
        subRegion = row.subRegion,
        label = formatLabel(row.subRegion.name),
        targetPercentLabel = String.format(Locale.US, "%.0f%%", targetPct),
        actualPercentLabel = String.format(Locale.US, "%.0f%%", actualPct),
        deltaPercentLabel = if (isBonusOnly) {
          "Bonus (0%)"
        } else {
          String.format(Locale.US, "%s%.0f%%", sign, abs(deltaPct))
        },
        targetFraction = row.targetShare.toFloat().coerceIn(0f, 1f),
        actualFraction = row.actualShare.toFloat().coerceIn(0f, 1f),
        isBonusOnly = isBonusOnly,
      )
    }
    return UiLoadState.Success(
      SubRegionOverlayContent(
        muscleId = comparison.muscleId,
        window = comparison.window,
        rows = rowItems,
        l1ErrorLabel = String.format(Locale.US, "%.1f%%", comparison.l1Error * 100.0),
        recentBalanceBonusEarned = comparison.recentBalanceBonusEarned,
      ),
    )
  }

  private fun formatLabel(enumName: String): String =
    enumName.split('_').joinToString(" ") { part ->
      part.lowercase(Locale.US).replaceFirstChar { ch -> ch.titlecase(Locale.US) }
    }
}
