package me.fru1t.gitgood.feature.settings.contract

import androidx.compose.runtime.Immutable
import java.time.DayOfWeek
import me.fru1t.gitgood.core.contracts.nav.SettingsSection
import me.fru1t.gitgood.core.contracts.settings.DataFileMeta
import me.fru1t.gitgood.core.model.ChimeSound
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.VibrateIntensity
import me.fru1t.gitgood.core.model.VibratePattern
import me.fru1t.gitgood.core.ui.UiLoadState

/** Runtime status for API 33+ `POST_NOTIFICATIONS` permission. */
enum class NotificationPermissionStatus {
  UNKNOWN,
  NOT_REQUIRED,
  GRANTED,
  DENIED,
}

/** Severity level for inline feedback banners on the Settings screen. */
enum class SettingsBannerKind {
  INFO,
  SUCCESS,
  ERROR,
}

/** Non-blocking status or error banner shown on the Settings screen. */
@Immutable
data class SettingsBanner(
  val kind: SettingsBannerKind,
  val message: String,
)

/** Inspected backup file metadata awaiting explicit destructive overwrite confirmation. */
@Immutable
data class PendingRestorePreview(
  val srcUri: String,
  val meta: DataFileMeta,
  val exportedAtFormatted: String,
)

/**
 * Complete UI data snapshot for View 30 (Settings).
 *
 * Saved Gemini keys are never decrypted or hydrated into UI state; [geminiApiKeyDraft] holds only
 * unsaved user input and is cleared immediately upon save.
 */
@Immutable
data class SettingsContent(
  val unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  val weekStartDay: DayOfWeek = DayOfWeek.MONDAY,
  val playerVisualMode: PlayerVisualMode = PlayerVisualMode.MALE,
  val vibratePattern: VibratePattern = VibratePattern.DOUBLE,
  val vibrateIntensity: VibrateIntensity = VibrateIntensity.MEDIUM,
  val chimeSound: ChimeSound = ChimeSound.DEFAULT_CHIME,
  val chimeVolume: Float = 0.8f,
  val isGeminiKeyConfigured: Boolean = false,
  val geminiApiKeyDraft: String = "",
  val geminiKeyInputError: String? = null,
  val isSavingGeminiKey: Boolean = false,
  val isTestingGeminiConnection: Boolean = false,
  val geminiFeedback: SettingsBanner? = null,
  val showRemoveGeminiConfirmation: Boolean = false,
  val focusGeminiInputNonce: Int = 0,
  val lastExportAtUtc: Long? = null,
  val lastExportLabel: String = "Never exported",
  val notificationPermissionStatus: NotificationPermissionStatus = NotificationPermissionStatus.UNKNOWN,
  val showWeekStartPicker: Boolean = false,
  val pendingRestore: PendingRestorePreview? = null,
  val isExporting: Boolean = false,
  val isInspectingImport: Boolean = false,
  val isRestoring: Boolean = false,
  val banner: SettingsBanner? = null,
  val focusedSection: SettingsSection? = null,
)

@Immutable
data class SettingsUiState(
  val loadState: UiLoadState<SettingsContent> = UiLoadState.Loading,
)

sealed interface SettingsUiEvent {
  data object RetryLoad : SettingsUiEvent
  data object DismissBanner : SettingsUiEvent
  data class NotificationPermissionUpdated(val status: NotificationPermissionStatus) : SettingsUiEvent
  data object RequestNotificationPermissionClicked : SettingsUiEvent

  data class UnitSystemSelected(val unitSystem: UnitSystem) : SettingsUiEvent
  data object OpenWeekStartPicker : SettingsUiEvent
  data object DismissWeekStartPicker : SettingsUiEvent
  data class WeekStartDaySelected(val dayOfWeek: DayOfWeek) : SettingsUiEvent
  data class PlayerVisualModeSelected(val mode: PlayerVisualMode) : SettingsUiEvent

  data class VibratePatternSelected(val pattern: VibratePattern) : SettingsUiEvent
  data class VibrateIntensitySelected(val intensity: VibrateIntensity) : SettingsUiEvent
  data class ChimeSoundSelected(val sound: ChimeSound) : SettingsUiEvent
  data class ChimeVolumeChanged(val volume: Float) : SettingsUiEvent
  data object ChimeVolumeChangeFinished : SettingsUiEvent

  data class GeminiApiKeyDraftChanged(val value: String) : SettingsUiEvent
  data object SaveGeminiApiKeyClicked : SettingsUiEvent
  data object TestGeminiConnectionClicked : SettingsUiEvent
  data object RequestRemoveGeminiApiKey : SettingsUiEvent
  data object ConfirmRemoveGeminiApiKey : SettingsUiEvent
  data object DismissRemoveGeminiConfirmation : SettingsUiEvent

  data object ExportAllDataClicked : SettingsUiEvent
  data class ExportDestinationSelected(val destUri: String) : SettingsUiEvent
  data object ImportDataFileClicked : SettingsUiEvent
  data class ImportSourceSelected(val srcUri: String) : SettingsUiEvent
  data object SafPickerCancelled : SettingsUiEvent
  data object ConfirmRestoreOverwrite : SettingsUiEvent
  data object DismissRestoreConfirmation : SettingsUiEvent
  data object FitNotesImportClicked : SettingsUiEvent
}

sealed interface SettingsUiEffect {
  data class LaunchExportDocumentPicker(val suggestedFilename: String) : SettingsUiEffect
  data object LaunchImportDocumentPicker : SettingsUiEffect
  data object RequestNotificationPermission : SettingsUiEffect
  data object NavigateToFitNotesImport : SettingsUiEffect
  data object RestartAtTodayHub : SettingsUiEffect
}
