package me.fru1t.gitgood.feature.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import me.fru1t.gitgood.core.ui.components.HoloDeckTabBar
import me.fru1t.gitgood.core.ui.components.HoloDeckTabItem
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.settings.contract.NotificationPermissionStatus
import me.fru1t.gitgood.feature.settings.contract.SettingsContent
import me.fru1t.gitgood.feature.settings.contract.SettingsUiEvent
import me.fru1t.gitgood.feature.settings.mapper.SettingsUiMapper

@Composable
internal fun TimersAndAlertsSectionCard(
  content: SettingsContent,
  onEvent: (SettingsUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val chimeEnabled = content.chimeSound != ChimeSound.NONE
  val vibrateEnabled = content.vibratePattern != VibratePattern.NONE

  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.border,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(14.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("settings_section_timers"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Timers & Alerts",
        style = typography.titleLg,
        color = colors.inkPrimary,
      )

      NotificationStatusHeader(
        status = content.notificationPermissionStatus,
        onAllowClick = { onEvent(SettingsUiEvent.RequestNotificationPermissionClicked) },
      )

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "Chime Sound",
          style = typography.bodyMd,
          color = colors.inkPrimary,
        )
        HoloDeckTabBar(
          tabs = ChimeSound.entries.map { sound ->
            HoloDeckTabItem(
              id = sound.name,
              label = SettingsUiMapper.chimeSoundLabel(sound),
              accent = if (sound == ChimeSound.NONE) colors.inkMuted else colors.xp,
              testTag = "settings_chime_sound_${sound.name}",
            )
          },
          selectedTabId = content.chimeSound.name,
          onSelectTab = { id ->
            onEvent(SettingsUiEvent.ChimeSoundSelected(ChimeSound.valueOf(id)))
          },
          dense = true,
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Chime Volume (Media)",
            style = typography.bodyMd,
            color = if (chimeEnabled) colors.inkPrimary else colors.inkMuted,
          )
          Text(
            text = "${(content.chimeVolume * 100f).roundToInt()}%",
            style = typography.monoLabelSm,
            color = if (chimeEnabled) colors.xpHi else colors.inkMuted,
            modifier = Modifier.testTag("settings_chime_volume_value"),
          )
        }
        Slider(
          value = content.chimeVolume,
          onValueChange = { onEvent(SettingsUiEvent.ChimeVolumeChanged(it)) },
          onValueChangeFinished = { onEvent(SettingsUiEvent.ChimeVolumeChangeFinished) },
          enabled = chimeEnabled,
          valueRange = 0f..1f,
          colors = SliderDefaults.colors(
            thumbColor = colors.xpHi,
            activeTrackColor = colors.xp,
            inactiveTrackColor = colors.interactive,
            disabledThumbColor = colors.inkMuted,
            disabledActiveTrackColor = colors.borderStrong,
            disabledInactiveTrackColor = colors.completed,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_chime_volume_slider"),
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "Vibrate Pattern",
          style = typography.bodyMd,
          color = colors.inkPrimary,
        )
        HoloDeckTabBar(
          tabs = VibratePattern.entries.map { pattern ->
            HoloDeckTabItem(
              id = pattern.name,
              label = SettingsUiMapper.vibratePatternLabel(pattern),
              accent = if (pattern == VibratePattern.NONE) colors.inkMuted else colors.xp,
              testTag = "settings_vibrate_pattern_${pattern.name}",
            )
          },
          selectedTabId = content.vibratePattern.name,
          onSelectTab = { id ->
            onEvent(SettingsUiEvent.VibratePatternSelected(VibratePattern.valueOf(id)))
          },
          dense = true,
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "Vibrate Intensity",
          style = typography.bodyMd,
          color = if (vibrateEnabled) colors.inkPrimary else colors.inkMuted,
        )
        HoloDeckTabBar(
          tabs = VibrateIntensity.entries.map { intensity ->
            HoloDeckTabItem(
              id = intensity.name,
              label = SettingsUiMapper.vibrateIntensityLabel(intensity),
              accent = colors.xp,
              testTag = "settings_vibrate_intensity_${intensity.name}",
            )
          },
          selectedTabId = content.vibrateIntensity.name,
          onSelectTab = { id ->
            onEvent(SettingsUiEvent.VibrateIntensitySelected(VibrateIntensity.valueOf(id)))
          },
          dense = true,
          enabled = vibrateEnabled,
        )
      }
    }
  }
}

@Composable
private fun NotificationStatusHeader(
  status: NotificationPermissionStatus,
  onAllowClick: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val explanation =
    "Required to keep rest timer countdowns and alerts active while locked or in the background."

  if (status == NotificationPermissionStatus.DENIED) {
    ObsidianCard(
      containerColor = colors.legendarySoftFill,
      borderColor = colors.legendarySoftBorder,
      cornerRadius = GitGoodRadii.sm,
      contentPadding = PaddingValues(10.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = SettingsUiMapper.notificationStatusLabel(status),
          style = typography.labelSm,
          color = colors.legendaryHi,
          modifier = Modifier.testTag("settings_notification_status"),
        )
        Text(
          text = explanation,
          style = typography.labelSm,
          color = colors.inkSecondary,
        )
        Button(
          onClick = onAllowClick,
          shape = RoundedCornerShape(GitGoodRadii.sm),
          colors = ButtonDefaults.buttonColors(
            containerColor = colors.legendary,
            contentColor = colors.inkInverse,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 40.dp)
            .testTag("settings_request_notification_button"),
        ) {
          Text(text = "Allow Notifications", style = typography.labelSm)
        }
      }
    }
  } else {
    val statusColor = when (status) {
      NotificationPermissionStatus.GRANTED,
      NotificationPermissionStatus.NOT_REQUIRED -> colors.commitHi
      else -> colors.inkSecondary
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = SettingsUiMapper.notificationStatusLabel(status),
        style = typography.labelSm,
        color = statusColor,
        modifier = Modifier.testTag("settings_notification_status"),
      )
      Text(
        text = explanation,
        style = typography.labelSm,
        color = colors.inkSecondary,
      )
    }
  }
}
