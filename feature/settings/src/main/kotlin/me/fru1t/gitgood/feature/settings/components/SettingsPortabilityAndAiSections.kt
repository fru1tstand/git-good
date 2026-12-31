package me.fru1t.gitgood.feature.settings.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.settings.contract.SettingsBanner
import me.fru1t.gitgood.feature.settings.contract.SettingsBannerKind
import me.fru1t.gitgood.feature.settings.contract.SettingsContent
import me.fru1t.gitgood.feature.settings.contract.SettingsUiEvent

private data class BannerStyle(
  val containerColor: Color,
  val borderColor: Color,
  val textColor: Color,
  val prefix: String,
)

@Composable
internal fun SettingsStatusBanner(
  banner: SettingsBanner,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val style = when (banner.kind) {
    SettingsBannerKind.INFO -> BannerStyle(colors.xpSoftFill, colors.xpSoftBorder, colors.xpHi, "Info")
    SettingsBannerKind.SUCCESS ->
      BannerStyle(colors.commitSoftFill, colors.commitSoftBorder, colors.commitHi, "Success")
    SettingsBannerKind.ERROR ->
      BannerStyle(colors.destructiveSoftFill, colors.destructiveSoftBorder, colors.destructive, "Error")
  }

  ObsidianCard(
    containerColor = style.containerColor,
    borderColor = style.borderColor,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("settings_banner"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "${style.prefix}: ${banner.message}",
        style = typography.bodyMd,
        color = style.textColor,
        modifier = Modifier
          .weight(1f)
          .testTag("settings_banner_message"),
      )
      TextButton(
        onClick = onDismiss,
        colors = ButtonDefaults.textButtonColors(contentColor = colors.inkPrimary),
        modifier = Modifier.testTag("settings_banner_dismiss"),
      ) {
        Text(text = "Dismiss", style = typography.labelSm)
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
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val busy = content.isExporting || content.isInspectingImport || content.isRestoring

  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.border,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(14.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("settings_section_portability"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "Data Portability & Backup",
        style = typography.titleLg,
        color = colors.inkPrimary,
      )
      Text(
        text = "Exports and restores one versioned full-data JSON file via Android's file picker. API keys are never exported.",
        style = typography.bodyMd,
        color = colors.inkSecondary,
      )
      Text(
        text = content.lastExportLabel,
        style = typography.monoLabelSm,
        color = colors.inkMuted,
        modifier = Modifier.testTag("settings_last_export"),
      )

      if (content.isExporting || content.isInspectingImport) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_portability_loading"),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = colors.xp,
          )
          Text(
            text = if (content.isExporting) "Exporting data file..." else "Inspecting backup file...",
            style = typography.labelSm,
            color = colors.inkSecondary,
          )
        }
      }

      Button(
        onClick = { onEvent(SettingsUiEvent.ExportAllDataClicked) },
        enabled = !busy,
        shape = RoundedCornerShape(GitGoodRadii.md),
        colors = ButtonDefaults.buttonColors(
          containerColor = colors.xp,
          contentColor = colors.inkInverse,
          disabledContainerColor = colors.interactive,
          disabledContentColor = colors.inkMuted,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("settings_export_button"),
      ) {
        Text(text = "Export All Data (JSON)", style = typography.titleMd)
      }

      OutlinedButton(
        onClick = { onEvent(SettingsUiEvent.ImportDataFileClicked) },
        enabled = !busy,
        shape = RoundedCornerShape(GitGoodRadii.md),
        border = BorderStroke(1.dp, colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = colors.interactive,
          contentColor = colors.inkPrimary,
          disabledContainerColor = colors.completed,
          disabledContentColor = colors.inkMuted,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("settings_import_button"),
      ) {
        Text(text = "Import / Restore Data File", style = typography.titleMd)
      }

      OutlinedButton(
        onClick = { onEvent(SettingsUiEvent.FitNotesImportClicked) },
        enabled = !busy,
        shape = RoundedCornerShape(GitGoodRadii.md),
        border = BorderStroke(1.dp, colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = colors.interactive,
          contentColor = colors.inkPrimary,
          disabledContainerColor = colors.completed,
          disabledContentColor = colors.inkMuted,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("settings_fitnotes_import_button"),
      ) {
        Text(text = "Import FitNotes Backup (.fitnotes / CSV)", style = typography.titleMd)
      }
    }
  }
}
