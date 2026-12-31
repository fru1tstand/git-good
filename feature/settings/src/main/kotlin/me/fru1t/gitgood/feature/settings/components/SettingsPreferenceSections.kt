package me.fru1t.gitgood.feature.settings.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.HoloDeckTabBar
import me.fru1t.gitgood.core.ui.components.HoloDeckTabItem
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.settings.contract.SettingsContent
import me.fru1t.gitgood.feature.settings.contract.SettingsUiEvent
import me.fru1t.gitgood.feature.settings.mapper.SettingsUiMapper

@Composable
internal fun GeneralSettingsSectionCard(
  content: SettingsContent,
  onEvent: (SettingsUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.border,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(14.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("settings_section_general"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "General",
        style = typography.titleLg,
        color = colors.inkPrimary,
      )

      GeneralTableRow(label = "Units", rowTag = "settings_section_units") {
        HoloDeckTabBar(
          tabs = UnitSystem.entries.map { option ->
            HoloDeckTabItem(
              id = option.name,
              label = SettingsUiMapper.unitSystemLabel(option),
              accent = colors.xp,
              testTag = "settings_unit_${option.name}",
            )
          },
          selectedTabId = content.unitSystem.name,
          onSelectTab = { id -> onEvent(SettingsUiEvent.UnitSystemSelected(UnitSystem.valueOf(id))) },
          dense = true,
        )
      }

      HorizontalDivider(color = colors.border)

      GeneralTableRow(label = "Schedule", rowTag = "settings_section_schedule") {
        Surface(
          onClick = { onEvent(SettingsUiEvent.OpenWeekStartPicker) },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = colors.interactive,
          border = BorderStroke(1.dp, colors.borderStrong),
          modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 40.dp)
            .testTag("settings_week_start_button"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = SettingsUiMapper.dayOfWeekLabel(content.weekStartDay),
              style = typography.bodyMd,
              color = colors.inkPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier
                .weight(1f)
                .testTag("settings_week_start_value"),
            )
            GitGoodIcon(
              icon = GitGoodIconType.CHEVRON_DOWN,
              contentDescription = null,
              tint = colors.inkSecondary,
              size = 16.dp,
            )
          }
        }
      }

      HorizontalDivider(color = colors.border)

      GeneralTableRow(label = "Player Visual", rowTag = "settings_section_player_visual") {
        HoloDeckTabBar(
          tabs = PlayerVisualMode.entries.map { mode ->
            HoloDeckTabItem(
              id = mode.name,
              label = SettingsUiMapper.playerVisualModeLabel(mode),
              accent = colors.xp,
              testTag = "settings_player_visual_${mode.name}",
            )
          },
          selectedTabId = content.playerVisualMode.name,
          onSelectTab = { id ->
            onEvent(SettingsUiEvent.PlayerVisualModeSelected(PlayerVisualMode.valueOf(id)))
          },
          dense = true,
        )
      }

      HorizontalDivider(color = colors.border)

      GeminiInlineRow(content = content, onEvent = onEvent)
    }
  }
}

@Composable
private fun GeneralTableRow(
  label: String,
  rowTag: String,
  modifier: Modifier = Modifier,
  control: @Composable () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Row(
    modifier = modifier
      .fillMaxWidth()
      .testTag(rowTag),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = typography.bodyMd,
      color = colors.inkPrimary,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(0.36f),
    )
    Box(modifier = Modifier.weight(0.64f)) {
      control()
    }
  }
}
