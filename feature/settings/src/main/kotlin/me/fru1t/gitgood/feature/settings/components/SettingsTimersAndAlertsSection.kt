package me.fru1t.gitgood.feature.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.ChimeSound
import me.fru1t.gitgood.core.model.VibrateIntensity
import me.fru1t.gitgood.core.model.VibratePattern
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.feature.settings.contract.NotificationPermissionStatus
import me.fru1t.gitgood.feature.settings.contract.SettingsContent
import me.fru1t.gitgood.feature.settings.contract.SettingsUiEvent
import me.fru1t.gitgood.feature.settings.mapper.SettingsUiMapper

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimersAndAlertsSectionCard(
  content: SettingsContent,
  onEvent: (SettingsUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("settings_section_timers"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "Timers & Alerts")
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(text = "Default Rest Timer")
          Text(
            text = UnitFormatters.formatDuration(content.defaultRestSeconds),
            modifier = Modifier.testTag("settings_rest_timer_value"),
          )
        }
        OutlinedButton(
          onClick = { onEvent(SettingsUiEvent.OpenRestDurationPicker) },
          modifier = Modifier.testTag("settings_rest_timer_button"),
        ) {
          Text(text = "Set Duration")
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = "Media-Channel Audio Alert")
        Switch(
          checked = content.isAudioAlertEnabled,
          onCheckedChange = { onEvent(SettingsUiEvent.AudioAlertEnabledChanged(it)) },
          modifier = Modifier.testTag("settings_audio_toggle"),
        )
      }

      Text(text = "Chime Sound")
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        ChimeSound.entries.forEach { sound ->
          SelectableChipButton(
            label = SettingsUiMapper.chimeSoundLabel(sound),
            selected = content.chimeSound == sound,
            onClick = { onEvent(SettingsUiEvent.ChimeSoundSelected(sound)) },
            tag = "settings_chime_sound_${sound.name}",
          )
        }
      }

      Text(
        text = "Chime Volume (Media): ${(content.chimeVolume * 100f).roundToInt()}%",
        modifier = Modifier.testTag("settings_chime_volume_value"),
      )
      Slider(
        value = content.chimeVolume,
        onValueChange = { onEvent(SettingsUiEvent.ChimeVolumeChanged(it)) },
        valueRange = 0f..1f,
        modifier = Modifier.fillMaxWidth().testTag("settings_chime_volume_slider"),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = "Vibrate on Rest Finish")
        Switch(
          checked = content.vibrateEnabled,
          onCheckedChange = { onEvent(SettingsUiEvent.VibrateEnabledChanged(it)) },
          modifier = Modifier.testTag("settings_vibrate_toggle"),
        )
      }

      Text(text = "Vibrate Pattern")
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        VibratePattern.entries.forEach { pattern ->
          SelectableChipButton(
            label = SettingsUiMapper.vibratePatternLabel(pattern),
            selected = content.vibratePattern == pattern,
            onClick = { onEvent(SettingsUiEvent.VibratePatternSelected(pattern)) },
            tag = "settings_vibrate_pattern_${pattern.name}",
          )
        }
      }

      Text(text = "Vibrate Intensity")
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        VibrateIntensity.entries.forEach { intensity ->
          SelectableChipButton(
            label = SettingsUiMapper.vibrateIntensityLabel(intensity),
            selected = content.vibrateIntensity == intensity,
            onClick = { onEvent(SettingsUiEvent.VibrateIntensitySelected(intensity)) },
            tag = "settings_vibrate_intensity_${intensity.name}",
          )
        }
      }

      OutlinedButton(
        onClick = { onEvent(SettingsUiEvent.TestAlertClicked) },
        modifier = Modifier.fillMaxWidth().testTag("settings_test_alert_button"),
      ) {
        Text(text = "Test Alert")
      }

      Text(
        text = SettingsUiMapper.notificationStatusLabel(content.notificationPermissionStatus),
        modifier = Modifier.testTag("settings_notification_status"),
      )
      if (content.notificationPermissionStatus == NotificationPermissionStatus.DENIED) {
        OutlinedButton(
          onClick = { onEvent(SettingsUiEvent.RequestNotificationPermissionClicked) },
          modifier = Modifier.testTag("settings_request_notification_button"),
        ) {
          Text(text = "Request Notification Permission")
        }
      }
    }
  }
}
