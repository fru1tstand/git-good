package me.fru1t.gitgood.feature.settings.screen

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import java.time.DayOfWeek
import me.fru1t.gitgood.core.model.ChimeSound
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.VibrateIntensity
import me.fru1t.gitgood.core.model.VibratePattern
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.settings.contract.NotificationPermissionStatus
import me.fru1t.gitgood.feature.settings.contract.SettingsContent
import me.fru1t.gitgood.feature.settings.contract.SettingsUiState

private const val CANVAS_BG = 0xFF0B0E14

@Preview(name = "Settings Folded (344dp)", widthDp = 344, heightDp = 960, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun SettingsFolded344Preview() {
  SettingsPreviewHost(defaultPreviewContent())
}

@Preview(name = "Settings Phone Default (390dp)", widthDp = 390, heightDp = 960, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun SettingsPhoneDefaultPreview() {
  SettingsPreviewHost(defaultPreviewContent())
}

@Preview(
  name = "Settings Phone Denied + Configured (390dp)",
  widthDp = 390,
  heightDp = 960,
  showBackground = true,
  backgroundColor = CANVAS_BG,
)
@Composable
private fun SettingsPhoneDeniedAndConfiguredPreview() {
  SettingsPreviewHost(
    SettingsContent(
      unitSystem = UnitSystem.METRIC,
      weekStartDay = DayOfWeek.SUNDAY,
      playerVisualMode = PlayerVisualMode.FEMALE,
      vibratePattern = VibratePattern.NONE,
      vibrateIntensity = VibrateIntensity.STRONG,
      chimeSound = ChimeSound.NONE,
      chimeVolume = 0.6f,
      isGeminiKeyConfigured = true,
      lastExportLabel = "Last exported: 2026-01-15 12:00",
      notificationPermissionStatus = NotificationPermissionStatus.DENIED,
    ),
  )
}

@Preview(name = "Settings Unfolded (674dp)", widthDp = 674, heightDp = 960, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun SettingsUnfolded674Preview() {
  SettingsPreviewHost(defaultPreviewContent())
}

@Composable
private fun SettingsPreviewHost(content: SettingsContent) {
  GitGoodTheme {
    SettingsContentView(
      state = SettingsUiState(loadState = UiLoadState.Success(content)),
      onEvent = {},
      onNavigateBack = {},
    )
  }
}

private fun defaultPreviewContent(): SettingsContent = SettingsContent(
  unitSystem = UnitSystem.IMPERIAL,
  weekStartDay = DayOfWeek.MONDAY,
  playerVisualMode = PlayerVisualMode.MALE,
  vibratePattern = VibratePattern.DOUBLE,
  vibrateIntensity = VibrateIntensity.MEDIUM,
  chimeSound = ChimeSound.DEFAULT_CHIME,
  chimeVolume = 0.8f,
  isGeminiKeyConfigured = false,
  lastExportLabel = "Never exported",
  notificationPermissionStatus = NotificationPermissionStatus.GRANTED,
)
