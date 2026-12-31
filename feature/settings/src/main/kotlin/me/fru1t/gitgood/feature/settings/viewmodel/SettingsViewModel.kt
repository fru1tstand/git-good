package me.fru1t.gitgood.feature.settings.viewmodel

import androidx.lifecycle.SavedStateHandle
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.branches.GeminiGateway
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.nav.SettingsSection
import me.fru1t.gitgood.core.contracts.settings.CredentialStore
import me.fru1t.gitgood.core.contracts.settings.ExportDataFileUseCase
import me.fru1t.gitgood.core.contracts.settings.ImportDataFileUseCase
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.model.ChimeSound
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.VibrateIntensity
import me.fru1t.gitgood.core.model.VibratePattern
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.settings.contract.NotificationPermissionStatus
import me.fru1t.gitgood.feature.settings.contract.SettingsBanner
import me.fru1t.gitgood.feature.settings.contract.SettingsBannerKind
import me.fru1t.gitgood.feature.settings.contract.SettingsContent
import me.fru1t.gitgood.feature.settings.contract.SettingsUiEffect
import me.fru1t.gitgood.feature.settings.contract.SettingsUiEvent
import me.fru1t.gitgood.feature.settings.contract.SettingsUiState
import me.fru1t.gitgood.feature.settings.mapper.SettingsUiMapper

@HiltViewModel
class SettingsViewModel @Inject constructor(
  private val preferencesStore: PreferencesStore,
  private val credentialStore: CredentialStore,
  exportDataFileUseCase: ExportDataFileUseCase,
  importDataFileUseCase: ImportDataFileUseCase,
  geminiGateway: GeminiGateway,
  private val timerServiceController: TimerServiceController,
  private val clockProvider: ClockProvider,
  private val dispatchers: DispatcherProvider,
  savedStateHandle: SavedStateHandle,
) : ViewModel() {

  private val focusSection: SettingsSection? = SettingsStateHelpers.resolveFocusSection(savedStateHandle)
  private val actions = SettingsPortabilityActions(
    preferencesStore = preferencesStore,
    credentialStore = credentialStore,
    exportDataFileUseCase = exportDataFileUseCase,
    importDataFileUseCase = importDataFileUseCase,
    geminiGateway = geminiGateway,
    clockProvider = clockProvider,
  )

  private val _uiState = MutableStateFlow(SettingsUiState())
  val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<SettingsUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<SettingsUiEffect> = _effects.asSharedFlow()

  private var observeJob: Job? = null
  private var latestPermissionStatus: NotificationPermissionStatus =
    NotificationPermissionStatus.UNKNOWN

  init {
    observeSettings()
  }

  fun onEvent(event: SettingsUiEvent) {
    val currentSuccess = (_uiState.value.loadState as? UiLoadState.Success)?.data
    if (currentSuccess != null && SettingsStateHelpers.applyModalOrUiToggleEvent(currentSuccess, event) != null) {
      updateSuccess { current -> SettingsStateHelpers.applyModalOrUiToggleEvent(current, event) ?: current }
      return
    }
    when (event) {
      SettingsUiEvent.RetryLoad -> observeSettings()
      is SettingsUiEvent.NotificationPermissionUpdated -> {
        latestPermissionStatus = event.status
        updateSuccess { it.copy(notificationPermissionStatus = event.status) }
      }
      SettingsUiEvent.RequestNotificationPermissionClicked ->
        _effects.tryEmit(SettingsUiEffect.RequestNotificationPermission)
      is SettingsUiEvent.UnitSystemSelected -> updatePreferences { it.copy(unitSystem = event.unitSystem) }
      is SettingsUiEvent.WeekStartDaySelected -> {
        updateSuccess { it.copy(showWeekStartPicker = false) }
        updatePreferences { it.copy(weekStartDay = event.dayOfWeek) }
      }
      is SettingsUiEvent.PlayerVisualModeSelected ->
        updatePreferences { it.copy(playerVisualMode = event.mode) }
      is SettingsUiEvent.VibratePatternSelected -> {
        val intensity = currentSuccess?.vibrateIntensity ?: VibrateIntensity.MEDIUM
        updateSuccess { it.copy(vibratePattern = event.pattern) }
        updatePreferences { it.copy(vibratePattern = event.pattern) }
        if (event.pattern != VibratePattern.NONE) timerServiceController.previewVibration(event.pattern, intensity)
      }
      is SettingsUiEvent.VibrateIntensitySelected -> {
        val pattern = currentSuccess?.vibratePattern ?: VibratePattern.DOUBLE
        updateSuccess { it.copy(vibrateIntensity = event.intensity) }
        updatePreferences { it.copy(vibrateIntensity = event.intensity) }
        if (pattern != VibratePattern.NONE) timerServiceController.previewVibration(pattern, event.intensity)
      }
      is SettingsUiEvent.ChimeSoundSelected -> {
        val volume = currentSuccess?.chimeVolume ?: 0.8f
        updateSuccess { it.copy(chimeSound = event.sound) }
        updatePreferences { it.copy(chimeSound = event.sound) }
        if (event.sound != ChimeSound.NONE) timerServiceController.previewChime(event.sound, volume)
      }
      is SettingsUiEvent.ChimeVolumeChanged ->
        updateSuccess { it.copy(chimeVolume = event.volume.coerceIn(0f, 1f)) }
      SettingsUiEvent.ChimeVolumeChangeFinished -> {
        val content = currentSuccess ?: return
        updatePreferences { it.copy(chimeVolume = content.chimeVolume) }
        if (content.chimeSound != ChimeSound.NONE) {
          timerServiceController.previewChime(content.chimeSound, content.chimeVolume)
        }
      }
      SettingsUiEvent.SaveGeminiApiKeyClicked -> saveGeminiKey()
      SettingsUiEvent.TestGeminiConnectionClicked -> testGeminiConnection()
      SettingsUiEvent.ConfirmRemoveGeminiApiKey -> removeGeminiKey()
      SettingsUiEvent.ExportAllDataClicked -> {
        val filename = SettingsUiMapper.suggestedExportFilename(clockProvider.currentLocalDate())
        _effects.tryEmit(SettingsUiEffect.LaunchExportDocumentPicker(filename))
      }
      is SettingsUiEvent.ExportDestinationSelected -> exportToUri(event.destUri)
      SettingsUiEvent.ImportDataFileClicked -> _effects.tryEmit(SettingsUiEffect.LaunchImportDocumentPicker)
      is SettingsUiEvent.ImportSourceSelected -> inspectImportUri(event.srcUri)
      SettingsUiEvent.SafPickerCancelled -> updateSuccess {
        it.copy(banner = SettingsBanner(SettingsBannerKind.INFO, "File selection cancelled."))
      }
      SettingsUiEvent.ConfirmRestoreOverwrite -> executeRestoreOverwrite()
      SettingsUiEvent.FitNotesImportClicked -> _effects.tryEmit(SettingsUiEffect.NavigateToFitNotesImport)
      else -> Unit
    }
  }

  private fun observeSettings() {
    observeJob?.cancel()
    _uiState.value = SettingsUiState(loadState = UiLoadState.Loading)
    observeJob = viewModelScope.launch(dispatchers.io) {
      combine(preferencesStore.observePreferences(), credentialStore.isGeminiKeyConfigured()) { prefs, configured ->
        prefs to configured
      }
        .catch { error ->
          _uiState.value = SettingsUiState(
            loadState = UiLoadState.Error(error.message ?: "Unable to load settings.", "Retry"),
          )
        }
        .collect { (prefs, configured) ->
          _uiState.update { state ->
            val existing = (state.loadState as? UiLoadState.Success)?.data
            val next = SettingsStateHelpers.mergePreferencesIntoContent(
              existing = existing,
              prefs = prefs,
              isKeyConfigured = configured,
              zoneId = clockProvider.currentZoneId(),
              latestPermissionStatus = latestPermissionStatus,
              focusSection = focusSection,
            )
            SettingsUiState(loadState = UiLoadState.Success(next))
          }
        }
    }
  }

  private fun updatePreferences(transform: (UserPreferences) -> UserPreferences) {
    viewModelScope.launch(dispatchers.io) { preferencesStore.updatePreferences(transform) }
  }

  private fun saveGeminiKey() {
    val current = (_uiState.value.loadState as? UiLoadState.Success)?.data ?: return
    val trimmedKey = current.geminiApiKeyDraft.trim()
    if (trimmedKey.isEmpty()) {
      updateSuccess { it.copy(geminiKeyInputError = "Enter a valid Gemini API key") }
      return
    }
    updateSuccess { it.copy(isSavingGeminiKey = true, geminiKeyInputError = null, geminiFeedback = null) }
    viewModelScope.launch(dispatchers.io) {
      val feedback = actions.saveGeminiKey(trimmedKey)
      updateSuccess {
        it.copy(geminiApiKeyDraft = "", isSavingGeminiKey = false, geminiKeyInputError = null, geminiFeedback = feedback)
      }
    }
  }

  private fun testGeminiConnection() {
    val current = (_uiState.value.loadState as? UiLoadState.Success)?.data ?: return
    if (current.isTestingGeminiConnection || current.isSavingGeminiKey) return
    updateSuccess { it.copy(isTestingGeminiConnection = true, geminiFeedback = null) }
    viewModelScope.launch(dispatchers.io) {
      val feedback = actions.testGeminiConnection()
      updateSuccess { it.copy(isTestingGeminiConnection = false, geminiFeedback = feedback) }
    }
  }

  private fun removeGeminiKey() {
    updateSuccess { it.copy(showRemoveGeminiConfirmation = false) }
    viewModelScope.launch(dispatchers.io) {
      val feedback = actions.removeGeminiKey()
      updateSuccess {
        it.copy(geminiApiKeyDraft = "", geminiKeyInputError = null, showRemoveGeminiConfirmation = false, geminiFeedback = feedback)
      }
    }
  }

  private fun exportToUri(destUri: String) {
    val current = (_uiState.value.loadState as? UiLoadState.Success)?.data ?: return
    if (current.isExporting) return
    updateSuccess { it.copy(isExporting = true, banner = null) }
    viewModelScope.launch(dispatchers.io) {
      val banner = actions.exportToUri(destUri)
      updateSuccess { it.copy(isExporting = false, banner = banner) }
    }
  }

  private fun inspectImportUri(srcUri: String) {
    val current = (_uiState.value.loadState as? UiLoadState.Success)?.data ?: return
    if (current.isInspectingImport || current.isRestoring) return
    updateSuccess { it.copy(isInspectingImport = true, banner = null) }
    viewModelScope.launch(dispatchers.io) {
      when (val result = actions.inspectImportUri(srcUri)) {
        is AppResult.Ok -> updateSuccess { it.copy(isInspectingImport = false, pendingRestore = result.value) }
        is AppResult.Err -> {
          val msg = SettingsUiMapper.formatAppError(result.error)
          updateSuccess {
            it.copy(
              isInspectingImport = false,
              pendingRestore = null,
              banner = SettingsBanner(SettingsBannerKind.ERROR, msg),
            )
          }
        }
      }
    }
  }

  private fun executeRestoreOverwrite() {
    val current = (_uiState.value.loadState as? UiLoadState.Success)?.data ?: return
    val pending = current.pendingRestore ?: return
    if (current.isRestoring) return
    updateSuccess { it.copy(isRestoring = true, banner = null) }
    viewModelScope.launch(dispatchers.io) {
      when (val result = actions.restoreOverwrite(pending.srcUri)) {
        is AppResult.Ok -> {
          updateSuccess { it.copy(isRestoring = false, pendingRestore = null) }
          _effects.tryEmit(SettingsUiEffect.RestartAtTodayHub)
        }
        is AppResult.Err -> {
          val msg = SettingsUiMapper.formatAppError(result.error)
          updateSuccess {
            it.copy(
              isRestoring = false,
              pendingRestore = null,
              banner = SettingsBanner(SettingsBannerKind.ERROR, msg),
            )
          }
        }
      }
    }
  }

  private inline fun updateSuccess(transform: (SettingsContent) -> SettingsContent) {
    _uiState.update { state ->
      val current = state.loadState
      if (current is UiLoadState.Success) state.copy(loadState = UiLoadState.Success(transform(current.data)))
      else state
    }
  }
}
