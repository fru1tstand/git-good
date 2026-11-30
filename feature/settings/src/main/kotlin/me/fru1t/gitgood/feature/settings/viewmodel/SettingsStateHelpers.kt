package me.fru1t.gitgood.feature.settings.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.toRoute
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SettingsSection
import me.fru1t.gitgood.core.model.ChimeSound
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.feature.settings.contract.GeminiModalState
import me.fru1t.gitgood.feature.settings.contract.NotificationPermissionStatus
import me.fru1t.gitgood.feature.settings.contract.SettingsContent
import me.fru1t.gitgood.feature.settings.contract.SettingsUiEvent
import me.fru1t.gitgood.feature.settings.mapper.SettingsUiMapper

/** Pure state-merging and validation helpers for [SettingsViewModel]. */
internal object SettingsStateHelpers {

  fun applyModalOrUiToggleEvent(
    content: SettingsContent,
    event: SettingsUiEvent,
  ): SettingsContent? = when (event) {
    SettingsUiEvent.DismissBanner -> content.copy(banner = null)
    SettingsUiEvent.OpenWeekStartPicker -> content.copy(showWeekStartPicker = true)
    SettingsUiEvent.DismissWeekStartPicker -> content.copy(showWeekStartPicker = false)
    SettingsUiEvent.OpenRestDurationPicker -> content.copy(showRestDurationPicker = true)
    SettingsUiEvent.DismissRestDurationPicker -> content.copy(showRestDurationPicker = false)
    SettingsUiEvent.OpenGeminiModal -> content.copy(geminiModal = GeminiModalState(isOpen = true))
    SettingsUiEvent.DismissGeminiModal -> content.copy(geminiModal = GeminiModalState(isOpen = false))
    is SettingsUiEvent.GeminiApiKeyDraftChanged -> content.copy(
      geminiModal = content.geminiModal.copy(
        apiKeyDraft = event.value,
        keyInputError = null,
        testFeedback = null,
      ),
    )
    SettingsUiEvent.RequestRemoveGeminiApiKey -> content.copy(
      geminiModal = content.geminiModal.copy(showRemoveConfirmation = true),
    )
    SettingsUiEvent.DismissRemoveGeminiConfirmation -> content.copy(
      geminiModal = content.geminiModal.copy(showRemoveConfirmation = false),
    )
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
      ageInput = prefs.age?.toString().orEmpty(),
      notificationPermissionStatus = latestPermissionStatus,
      geminiModal = GeminiModalState(isOpen = focusSection == SettingsSection.GEMINI_API_KEY),
      focusedSection = focusSection,
    )
    return base.copy(
      unitSystem = prefs.unitSystem,
      weekStartDay = prefs.weekStartDay,
      defaultRestSeconds = prefs.defaultRestSeconds,
      vibrateEnabled = prefs.vibrateEnabled,
      vibratePattern = prefs.vibratePattern,
      vibrateIntensity = prefs.vibrateIntensity,
      chimeSound = prefs.chimeSound,
      isAudioAlertEnabled = prefs.chimeSound != ChimeSound.NONE,
      chimeVolume = prefs.chimeVolume,
      selectedSex = prefs.sex,
      stickFigureMode = prefs.stickFigureMode,
      isGeminiKeyConfigured = isKeyConfigured,
      lastExportAtUtc = prefs.lastExportAtUtc,
      lastExportLabel = exportLabel,
    )
  }

  fun parseAgeInput(input: String): Pair<Int?, String?> {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return null to null
    val parsed = trimmed.toIntOrNull()
    return if (parsed == null || parsed !in 1..120) {
      null to "Enter age between 1 and 120"
    } else {
      parsed to null
    }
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
