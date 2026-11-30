package me.fru1t.gitgood.feature.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.feature.settings.contract.SettingsBanner
import me.fru1t.gitgood.feature.settings.contract.SettingsBannerKind
import me.fru1t.gitgood.feature.settings.contract.SettingsContent
import me.fru1t.gitgood.feature.settings.contract.SettingsUiEvent

@Composable
internal fun SettingsStatusBanner(
  banner: SettingsBanner,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val prefix = when (banner.kind) {
    SettingsBannerKind.INFO -> "Info"
    SettingsBannerKind.SUCCESS -> "Success"
    SettingsBannerKind.ERROR -> "Error"
  }
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("settings_banner"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "$prefix: ${banner.message}",
        modifier = Modifier.weight(1f).testTag("settings_banner_message"),
      )
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("settings_banner_dismiss"),
      ) {
        Text(text = "Dismiss")
      }
    }
  }
}

@Composable
internal fun GeminiIntegrationSectionCard(
  isGeminiKeyConfigured: Boolean,
  onOpenModal: () -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("settings_section_gemini"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "Gemini AI Integration (API-Key-Only)")
      Text(
        text = if (isGeminiKeyConfigured) {
          "Configured (encrypted with Android Keystore)"
        } else {
          "Not configured — Local Planner remains active"
        },
        modifier = Modifier.testTag("settings_gemini_status"),
      )
      OutlinedButton(
        onClick = onOpenModal,
        modifier = Modifier.fillMaxWidth().testTag("settings_open_gemini_modal_button"),
      ) {
        Text(text = if (isGeminiKeyConfigured) "Manage Gemini API Key" else "Configure Gemini API Key")
      }
    }
  }
}

@Composable
internal fun DataPortabilitySectionCard(
  content: SettingsContent,
  onEvent: (SettingsUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val busy = content.isExporting || content.isInspectingImport || content.isRestoring
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("settings_section_portability"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "Data Portability & Backup")
      Text(
        text = "Exports and restores one versioned full-data JSON file via Android's file picker. API keys are never exported.",
      )
      Text(
        text = content.lastExportLabel,
        modifier = Modifier.testTag("settings_last_export"),
      )

      if (content.isExporting || content.isInspectingImport) {
        Row(
          modifier = Modifier.fillMaxWidth().testTag("settings_portability_loading"),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CircularProgressIndicator()
          Text(
            text = if (content.isExporting) "Exporting data file..." else "Inspecting backup file...",
          )
        }
      }

      Button(
        onClick = { onEvent(SettingsUiEvent.ExportAllDataClicked) },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().testTag("settings_export_button"),
      ) {
        Text(text = "Export All Data (JSON)")
      }

      OutlinedButton(
        onClick = { onEvent(SettingsUiEvent.ImportDataFileClicked) },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().testTag("settings_import_button"),
      ) {
        Text(text = "Import / Restore Data File")
      }

      OutlinedButton(
        onClick = { onEvent(SettingsUiEvent.FitNotesImportClicked) },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().testTag("settings_fitnotes_import_button"),
      ) {
        Text(text = "Import FitNotes Backup (.fitnotes / CSV)")
      }
    }
  }
}
