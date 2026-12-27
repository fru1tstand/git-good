package me.fru1t.gitgood.feature.settings.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.nav.SettingsSection
import me.fru1t.gitgood.core.ui.DurationPickerDialog
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.feature.settings.components.AthleteProfileAndDisplaySectionCard
import me.fru1t.gitgood.feature.settings.components.BlockingRestoreProgressDialog
import me.fru1t.gitgood.feature.settings.components.DataPortabilitySectionCard
import me.fru1t.gitgood.feature.settings.components.GeminiApiKeyModal
import me.fru1t.gitgood.feature.settings.components.GeminiIntegrationSectionCard
import me.fru1t.gitgood.feature.settings.components.RestoreOverwriteConfirmationDialog
import me.fru1t.gitgood.feature.settings.components.ScheduleSectionCard
import me.fru1t.gitgood.feature.settings.components.SettingsStatusBanner
import me.fru1t.gitgood.feature.settings.components.TimersAndAlertsSectionCard
import me.fru1t.gitgood.feature.settings.components.UnitSystemSectionCard
import me.fru1t.gitgood.feature.settings.components.WeekStartDayPickerDialog
import me.fru1t.gitgood.feature.settings.contract.SettingsContent
import me.fru1t.gitgood.feature.settings.contract.SettingsUiEvent

@Composable
internal fun SettingsSectionsList(
  content: SettingsContent,
  onEvent: (SettingsUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val listState = rememberLazyListState()

  LaunchedEffect(content.focusedSection) {
    val targetIndex = when (content.focusedSection) {
      SettingsSection.UNITS -> 0
      SettingsSection.AUDIO_HAPTICS -> 2
      SettingsSection.ATHLETE_PROFILE -> 3
      SettingsSection.GEMINI_API_KEY -> 4
      SettingsSection.DATA_PORTABILITY -> 5
      null -> null
    }
    if (targetIndex != null) {
      listState.scrollToItem(targetIndex)
    }
  }

  LazyColumn(
    state = listState,
    modifier = modifier.testTag("settings_list"),
    contentPadding = PaddingValues(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    val banner = content.banner
    if (banner != null) {
      item(key = "banner") {
        SettingsStatusBanner(
          banner = banner,
          onDismiss = { onEvent(SettingsUiEvent.DismissBanner) },
        )
      }
    }

    item(key = "units") {
      UnitSystemSectionCard(
        unitSystem = content.unitSystem,
        onSelectUnitSystem = { onEvent(SettingsUiEvent.UnitSystemSelected(it)) },
      )
    }

    item(key = "schedule") {
      ScheduleSectionCard(content = content, onEvent = onEvent)
    }

    item(key = "timers") {
      TimersAndAlertsSectionCard(content = content, onEvent = onEvent)
    }

    item(key = "demographics") {
      AthleteProfileAndDisplaySectionCard(content = content, onEvent = onEvent)
    }

    item(key = "gemini") {
      GeminiIntegrationSectionCard(
        isGeminiKeyConfigured = content.isGeminiKeyConfigured,
        onOpenModal = { onEvent(SettingsUiEvent.OpenGeminiModal) },
      )
    }

    item(key = "portability") {
      DataPortabilitySectionCard(content = content, onEvent = onEvent)
    }
  }
}

@Composable
internal fun SettingsModalHost(
  content: SettingsContent,
  onEvent: (SettingsUiEvent) -> Unit,
) {
  if (content.showWeekStartPicker) {
    WeekStartDayPickerDialog(
      selectedDay = content.weekStartDay,
      onSelect = { onEvent(SettingsUiEvent.WeekStartDaySelected(it)) },
      onDismiss = { onEvent(SettingsUiEvent.DismissWeekStartPicker) },
    )
  }

  if (content.showRestDurationPicker) {
    DurationPickerDialog(
      initialSeconds = content.defaultRestSeconds,
      title = "Default Rest Timer",
      tagPrefix = "settings_rest_duration_dialog",
      onConfirm = { onEvent(SettingsUiEvent.DefaultRestSecondsConfirmed(it)) },
      onDismiss = { onEvent(SettingsUiEvent.DismissRestDurationPicker) },
    )
  }

  if (content.geminiModal.isOpen) {
    GeminiApiKeyModal(
      modal = content.geminiModal,
      isGeminiKeyConfigured = content.isGeminiKeyConfigured,
      onEvent = onEvent,
    )
  }

  val pendingRestore = content.pendingRestore
  if (pendingRestore != null && !content.isRestoring) {
    RestoreOverwriteConfirmationDialog(
      pending = pendingRestore,
      onConfirm = { onEvent(SettingsUiEvent.ConfirmRestoreOverwrite) },
      onDismiss = { onEvent(SettingsUiEvent.DismissRestoreConfirmation) },
    )
  }

  if (content.isRestoring) {
    BlockingRestoreProgressDialog()
  }
}
