package me.fru1t.gitgood.feature.character.sheet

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
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.character.LedgerFilter
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.character.ObserveCharacterUseCase
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.common.PageCursor
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SubRegionCallerView
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.LogBodyweightUseCase
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.ui.UiLoadState

@HiltViewModel
class CharacterSheetViewModel @Inject constructor(
  private val observeCharacterUseCase: ObserveCharacterUseCase,
  private val ledgerStore: LedgerStore,
  private val bodyweightStore: BodyweightStore,
  private val logBodyweightUseCase: LogBodyweightUseCase,
  private val commitStore: CommitStore,
  private val preferencesStore: PreferencesStore,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private data class SheetAuxState(
    val bodyweight: PagedSlice<BodyweightRecord> = PagedSlice(),
    val ledger: PagedSlice<LedgerEntry> = PagedSlice(),
    val deletedCommitIds: Set<String> = emptySet(),
    val achievementFilter: AchievementFilter = AchievementFilter.ALL,
    val ledgerBucketFilter: LedgerBucketFilter = LedgerBucketFilter.ALL,
    val ledgerSourceFilter: LedgerSourceType? = null,
  )

  private val auxState = MutableStateFlow(SheetAuxState())
  private val uiExtras = MutableStateFlow<Pair<String?, BodyweightRowUi?>>(null to null)

  private val _uiState = MutableStateFlow(CharacterSheetUiState())
  val uiState: StateFlow<CharacterSheetUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<CharacterSheetUiEffect>(extraBufferCapacity = 16)
  val effects: SharedFlow<CharacterSheetUiEffect> = _effects.asSharedFlow()

  private var observeJob: Job? = null
  private var bodyweightJob: Job? = null
  private var ledgerJob: Job? = null

  init {
    startObserving()
    refreshBodyweightFirstPage()
    refreshLedgerFirstPage()
  }

  fun onEvent(event: CharacterSheetUiEvent) {
    when (event) {
      CharacterSheetUiEvent.OnForeground -> {
        refreshBodyweightFirstPage()
        refreshLedgerFirstPage()
      }
      CharacterSheetUiEvent.RetryObserve -> startObserving()
      CharacterSheetUiEvent.DismissActionError -> uiExtras.update { (_, p) -> null to p }
      CharacterSheetUiEvent.RecoveryWindowsClicked -> emitNavigate(NavRoute.RecoveryWindowManager())
      is CharacterSheetUiEvent.MuscleCardClicked -> emitNavigate(
        NavRoute.SubRegionOverlay(event.muscleId, SubRegionCallerView.CHARACTER_SHEET),
      )
      CharacterSheetUiEvent.LogBodyweightClicked -> emitNavigate(
        NavRoute.QuickBodyweightModal(null, BodyweightCallerContext.CHARACTER_SHEET),
      )
      is CharacterSheetUiEvent.EditBodyweightClicked -> emitNavigate(
        NavRoute.QuickBodyweightModal(event.recordId, BodyweightCallerContext.CHARACTER_SHEET),
      )
      is CharacterSheetUiEvent.RequestDeleteBodyweight -> uiExtras.update { (e, _) -> e to event.row }
      CharacterSheetUiEvent.CancelDeleteBodyweight -> uiExtras.update { (e, _) -> e to null }
      CharacterSheetUiEvent.ConfirmDeleteBodyweight -> confirmDeleteBodyweight()
      CharacterSheetUiEvent.LoadMoreBodyweight -> loadMoreBodyweight()
      CharacterSheetUiEvent.RetryBodyweight -> refreshBodyweightFirstPage()
      is CharacterSheetUiEvent.AchievementFilterSelected -> {
        auxState.update { it.copy(achievementFilter = event.filter) }
      }
      is CharacterSheetUiEvent.LedgerBucketFilterSelected -> {
        if (auxState.value.ledgerBucketFilter != event.filter) {
          auxState.update { it.copy(ledgerBucketFilter = event.filter) }
          refreshLedgerFirstPage()
        }
      }
      is CharacterSheetUiEvent.LedgerSourceFilterSelected -> {
        if (auxState.value.ledgerSourceFilter != event.sourceType) {
          auxState.update { it.copy(ledgerSourceFilter = event.sourceType) }
          refreshLedgerFirstPage()
        }
      }
      is CharacterSheetUiEvent.LedgerRowClicked -> handleLedgerRowClick(event.row)
      CharacterSheetUiEvent.LoadMoreLedger -> loadMoreLedger()
      CharacterSheetUiEvent.RetryLedger -> refreshLedgerFirstPage()
      is CharacterSheetUiEvent.RewindClicked -> emitNavigate(
        NavRoute.QuarterlyRewind(seasonId = event.seasonId.value),
      )
    }
  }

  private fun startObserving() {
    observeJob?.cancel()
    _uiState.update { it.copy(loadState = UiLoadState.Loading) }
    observeJob = viewModelScope.launch(dispatchers.main) {
      combine(
        observeCharacterUseCase.observeSheet(),
        preferencesStore.observePreferences(),
        auxState,
        uiExtras,
      ) { sheet, prefs, aux, (actionErr, pendingDelete) ->
        CharacterSheetUiState(
          loadState = UiLoadState.Success(
            CharacterSheetUiMapper.mapContent(
              sheet = sheet,
              unitSystem = prefs.unitSystem,
              bodyweight = aux.bodyweight,
              achievementFilter = aux.achievementFilter,
              ledgerBucketFilter = aux.ledgerBucketFilter,
              ledgerSourceFilter = aux.ledgerSourceFilter,
              ledger = aux.ledger,
              deletedCommitIds = aux.deletedCommitIds,
            ),
          ),
          actionErrorMessage = actionErr,
          pendingDeleteBodyweight = pendingDelete,
        )
      }
        .flowOn(dispatchers.default)
        .catch { error ->
          _uiState.update {
            it.copy(
              loadState = UiLoadState.Error(
                message = error.message ?: "Unable to load Character Sheet",
                retryLabel = "Retry",
              ),
            )
          }
        }
        .collect { _uiState.value = it }
    }
  }

  private fun refreshBodyweightFirstPage() = loadBodyweightPage(cursor = null, append = false)

  private fun loadMoreBodyweight() {
    val slice = auxState.value.bodyweight
    if (slice.isLoading || !slice.hasMore) return
    loadBodyweightPage(cursor = slice.nextCursor, append = true)
  }

  private fun loadBodyweightPage(cursor: PageCursor?, append: Boolean) {
    bodyweightJob?.cancel()
    auxState.update { it.copy(bodyweight = it.bodyweight.copy(isLoading = true, errorMessage = null)) }
    bodyweightJob = viewModelScope.launch(dispatchers.main) {
      runCatching {
        withContext(dispatchers.io) {
          bodyweightStore.getBodyweightPage(cursor = cursor, limit = PAGE_SIZE)
        }
      }.onSuccess { page ->
        auxState.update { current ->
          val merged = if (append) current.bodyweight.items + page.items else page.items
          current.copy(
            bodyweight = PagedSlice(merged, page.nextCursor, page.hasMore, isLoading = false, null),
          )
        }
      }.onFailure { error ->
        auxState.update { current ->
          current.copy(
            bodyweight = current.bodyweight.copy(
              isLoading = false,
              errorMessage = error.message ?: "Unable to load bodyweight records",
            ),
          )
        }
      }
    }
  }

  private fun refreshLedgerFirstPage() = loadLedgerPage(cursor = null, append = false)

  private fun loadMoreLedger() {
    val slice = auxState.value.ledger
    if (slice.isLoading || !slice.hasMore) return
    loadLedgerPage(cursor = slice.nextCursor, append = true)
  }

  private fun loadLedgerPage(cursor: PageCursor?, append: Boolean) {
    ledgerJob?.cancel()
    auxState.update { it.copy(ledger = it.ledger.copy(isLoading = true, errorMessage = null)) }
    val bucket = when (auxState.value.ledgerBucketFilter) {
      LedgerBucketFilter.ALL -> null
      LedgerBucketFilter.BUCKET_A -> XpBucket.A
      LedgerBucketFilter.BUCKET_B -> XpBucket.B
    }
    val filter = LedgerFilter(bucket = bucket, sourceType = auxState.value.ledgerSourceFilter)
    ledgerJob = viewModelScope.launch(dispatchers.main) {
      runCatching {
        withContext(dispatchers.io) {
          val page = ledgerStore.getLedgerPage(filter = filter, cursor = cursor, limit = PAGE_SIZE)
          val deleted = page.items.mapNotNull { it.commitId }.distinct().filter { id ->
            commitStore.observeCommitDetail(id).firstOrNull() == null
          }.toSet()
          page to deleted
        }
      }.onSuccess { (page, deletedInPage) ->
        auxState.update { current ->
          val merged = if (append) current.ledger.items + page.items else page.items
          val mergedDeleted = if (append) current.deletedCommitIds + deletedInPage else deletedInPage
          current.copy(
            ledger = PagedSlice(merged, page.nextCursor, page.hasMore, isLoading = false, null),
            deletedCommitIds = mergedDeleted,
          )
        }
      }.onFailure { error ->
        auxState.update { current ->
          current.copy(
            ledger = current.ledger.copy(
              isLoading = false,
              errorMessage = error.message ?: "Unable to load XP ledger",
            ),
          )
        }
      }
    }
  }

  private fun confirmDeleteBodyweight() {
    val pending = uiExtras.value.second ?: return
    uiExtras.update { (err, _) -> err to null }
    viewModelScope.launch(dispatchers.main) {
      when (val result = withContext(dispatchers.io) { logBodyweightUseCase.delete(pending.id) }) {
        is AppResult.Ok -> {
          refreshBodyweightFirstPage()
          refreshLedgerFirstPage()
        }
        is AppResult.Err -> {
          uiExtras.update { (_, p) -> "Unable to delete bodyweight entry: ${result.error}" to p }
        }
      }
    }
  }

  private fun handleLedgerRowClick(row: LedgerRowUi) {
    val commitId = row.commitId ?: return
    if (row.isCommitDeleted) return
    viewModelScope.launch(dispatchers.main) {
      val exists = withContext(dispatchers.io) {
        commitStore.observeCommitDetail(commitId).firstOrNull() != null
      }
      if (exists) {
        emitNavigate(NavRoute.CommitDetail(commitId = commitId))
      } else {
        auxState.update { it.copy(deletedCommitIds = it.deletedCommitIds + commitId) }
      }
    }
  }

  private fun emitNavigate(route: NavRoute) {
    _effects.tryEmit(CharacterSheetUiEffect.Navigate(route))
  }

  companion object {
    const val PAGE_SIZE = 50
  }
}
