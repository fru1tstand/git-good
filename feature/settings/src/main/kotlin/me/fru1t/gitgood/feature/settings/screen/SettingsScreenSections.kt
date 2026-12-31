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
import me.fru1t.gitgood.core.ui.ConfirmationDialog
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.feature.settings.components.BlockingRestoreProgressDialog
import me.fru1t.gitgood.feature.settings.components.DataPortabilitySectionCard
import me.fru1t.gitgood.feature.settings.components.GeneralSettingsSectionCard
import me.fru1t.gitgood.feature.settings.components.RestoreOverwriteConfirmationDialog
import me.fru1t.gitgood.feature.settings.components.SettingsStatusBanner
import me.fru1t.gitgood.feature.settings.components.TimersAndAlertsSectionCard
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
    val offset = if (content.banner != null) 1 else 0
    val targetIndex = when (content.focusedSection) {
      SettingsSection.UNITS,
      SettingsSection.GEMINI_API_KEY -> offset
      SettingsSection.AUDIO_HAPTICS -> offset + 1
      SettingsSection.DATA_PORTABILITY -> offset + 2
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

    item(key = "general") {
      GeneralSettingsSectionCard(content = content, onEvent = onEvent)
    }

    item(key = "timers") {
      TimersAndAlertsSectionCard(content = content, onEvent = onEvent)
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

  if (content.showRemoveGeminiConfirmation) {
    ConfirmationDialog(
      title = "Remove Gemini API Key?",
      body = "This deletes the stored key from Android Keystore. Local deterministic planning will remain active.",
      confirmLabel = "Remove Key",
      dismissLabel = "Cancel",
      isDestructive = true,
      tagPrefix = "settings_gemini_remove_dialog",
      onConfirm = { onEvent(SettingsUiEvent.ConfirmRemoveGeminiApiKey) },
      onDismiss = { onEvent(SettingsUiEvent.DismissRemoveGeminiConfirmation) },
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
