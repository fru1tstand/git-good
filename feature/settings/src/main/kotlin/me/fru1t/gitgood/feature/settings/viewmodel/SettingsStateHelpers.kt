package me.fru1t.gitgood.feature.settings.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.toRoute
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SettingsSection
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.feature.settings.contract.NotificationPermissionStatus
import me.fru1t.gitgood.feature.settings.contract.SettingsContent
import me.fru1t.gitgood.feature.settings.contract.SettingsUiEvent
import me.fru1t.gitgood.feature.settings.mapper.SettingsUiMapper

/** Pure state-merging and focus helpers for [SettingsViewModel]. */
internal object SettingsStateHelpers {

  fun applyModalOrUiToggleEvent(
    content: SettingsContent,
    event: SettingsUiEvent,
  ): SettingsContent? = when (event) {
    SettingsUiEvent.DismissBanner -> content.copy(banner = null)
    SettingsUiEvent.OpenWeekStartPicker -> content.copy(showWeekStartPicker = true)
    SettingsUiEvent.DismissWeekStartPicker -> content.copy(showWeekStartPicker = false)
    is SettingsUiEvent.GeminiApiKeyDraftChanged -> content.copy(
      geminiApiKeyDraft = event.value,
      geminiKeyInputError = null,
      geminiFeedback = null,
    )
    SettingsUiEvent.RequestRemoveGeminiApiKey -> content.copy(showRemoveGeminiConfirmation = true)
    SettingsUiEvent.DismissRemoveGeminiConfirmation -> content.copy(showRemoveGeminiConfirmation = false)
    SettingsUiEvent.DismissRestoreConfirmation -> content.copy(pendingRestore = null)
    else -> null
  }

  fun mergePreferencesIntoContent(
    existing: SettingsContent?,
    prefs: UserPreferences,
    isKeyConfigured: Boolean,
    zoneId: String,
    latestPermissionStatus: NotificationPermissionStatus,
    focusSection: SettingsSection?,
  ): SettingsContent {
    val exportLabel = SettingsUiMapper.formatLastExportLabel(prefs.lastExportAtUtc, zoneId)
    val base = existing ?: SettingsContent(
      notificationPermissionStatus = latestPermissionStatus,
      focusGeminiInputNonce = if (focusSection == SettingsSection.GEMINI_API_KEY) 1 else 0,
      focusedSection = focusSection,
    )
    return base.copy(
      unitSystem = prefs.unitSystem,
      weekStartDay = prefs.weekStartDay,
      playerVisualMode = prefs.playerVisualMode,
      vibratePattern = prefs.vibratePattern,
      vibrateIntensity = prefs.vibrateIntensity,
      chimeSound = prefs.chimeSound,
      chimeVolume = prefs.chimeVolume,
      isGeminiKeyConfigured = isKeyConfigured,
      lastExportAtUtc = prefs.lastExportAtUtc,
      lastExportLabel = exportLabel,
    )
  }

  fun resolveFocusSection(savedStateHandle: SavedStateHandle): SettingsSection? {
    val navRoute = runCatching { savedStateHandle.toRoute<NavRoute.Settings>() }.getOrNull()
    return when (val raw = savedStateHandle.get<Any?>("focusSection")) {
      is SettingsSection -> raw
      is String -> runCatching { SettingsSection.valueOf(raw) }.getOrNull()
      else -> navRoute?.focusSection
    }
  }
}
