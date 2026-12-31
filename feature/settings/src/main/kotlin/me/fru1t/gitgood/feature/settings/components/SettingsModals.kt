package me.fru1t.gitgood.feature.settings.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import me.fru1t.gitgood.core.contracts.settings.DataFilePortabilityGateway
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.settings.contract.PendingRestorePreview
import me.fru1t.gitgood.feature.settings.mapper.SettingsUiMapper

@Composable
internal fun WeekStartDayPickerDialog(
  selectedDay: DayOfWeek,
  onSelect: (DayOfWeek) -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  AlertDialog(
    onDismissRequest = onDismiss,
    shape = RoundedCornerShape(GitGoodRadii.lg),
    containerColor = colors.elevated,
    titleContentColor = colors.inkPrimary,
    textContentColor = colors.inkSecondary,
    modifier = Modifier.testTag("settings_week_start_dialog"),
    title = {
      Text(
        text = "Week-Start Day",
        style = typography.titleLg,
        color = colors.inkPrimary,
      )
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        DayOfWeek.entries.forEach { day ->
          val selected = day == selectedDay
          Surface(
            onClick = { onSelect(day) },
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = if (selected) colors.xpSoftFill else colors.interactive,
            border = BorderStroke(1.dp, if (selected) colors.xpSoftBorder else colors.borderStrong),
            modifier = Modifier
              .fillMaxWidth()
              .defaultMinSize(minHeight = 44.dp)
              .testTag("settings_week_start_option_${day.name}"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = SettingsUiMapper.dayOfWeekLabel(day),
                style = typography.bodyMd,
                color = if (selected) colors.xpHi else colors.inkPrimary,
              )
              if (selected) {
                GitGoodIcon(
                  icon = GitGoodIconType.CHECK,
                  contentDescription = null,
                  tint = colors.xpHi,
                  size = 18.dp,
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        colors = ButtonDefaults.textButtonColors(contentColor = colors.inkSecondary),
        modifier = Modifier.testTag("settings_week_start_dismiss"),
      ) {
        Text(text = "Cancel", style = typography.labelSm)
      }
    },
  )
}

@Composable
internal fun RestoreOverwriteConfirmationDialog(
  pending: PendingRestorePreview,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  AlertDialog(
    onDismissRequest = onDismiss,
    shape = RoundedCornerShape(GitGoodRadii.lg),
    containerColor = colors.elevated,
    titleContentColor = colors.inkPrimary,
    textContentColor = colors.inkSecondary,
    modifier = Modifier.testTag("settings_restore_confirm_dialog"),
    title = {
      Text(
        text = "Overwrite All Local Data?",
        style = typography.titleLg,
        color = colors.inkPrimary,
      )
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "Backup exported: ${pending.exportedAtFormatted}\n" +
            "Schema v${pending.meta.schemaVersion} • App ${pending.meta.appVersion}\n" +
            "Workouts: ${pending.meta.commitCount} • Exercises: ${pending.meta.exerciseCount} • Templates: ${pending.meta.templateCount}",
          style = typography.monoLabelSm,
          color = colors.inkSecondary,
          modifier = Modifier.testTag("settings_restore_confirm_meta"),
        )
        if (pending.meta.migrationRequired) {
          Text(
            text = "Forward migration required: schema v${pending.meta.schemaVersion} will be migrated to v${DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION}.",
            style = typography.labelSm,
            color = colors.xpHi,
            modifier = Modifier.testTag("settings_restore_migration_notice"),
          )
        }
        Text(
          text = "Warning: All current local workouts, exercises, branches, history, and preferences will be permanently overwritten. Safe Merge is not available in v1.",
          style = typography.bodyMd,
          color = colors.inkPrimary,
          modifier = Modifier.testTag("settings_restore_overwrite_warning"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        shape = RoundedCornerShape(GitGoodRadii.sm),
        colors = ButtonDefaults.buttonColors(
          containerColor = colors.destructive,
          contentColor = colors.inkPrimary,
        ),
        modifier = Modifier.testTag("settings_restore_confirm_button"),
      ) {
        Text(text = "Overwrite & Restore", style = typography.labelSm)
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        colors = ButtonDefaults.textButtonColors(contentColor = colors.inkSecondary),
        modifier = Modifier.testTag("settings_restore_cancel_button"),
      ) {
        Text(text = "Cancel", style = typography.labelSm)
      }
    },
  )
}

@Composable
internal fun BlockingRestoreProgressDialog() {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  AlertDialog(
    onDismissRequest = {},
    shape = RoundedCornerShape(GitGoodRadii.lg),
    containerColor = colors.elevated,
    titleContentColor = colors.inkPrimary,
    textContentColor = colors.inkSecondary,
    modifier = Modifier.testTag("settings_restore_progress_dialog"),
    title = {
      Text(
        text = "Restoring Backup",
        style = typography.titleLg,
        color = colors.inkPrimary,
      )
    },
    text = {
      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CircularProgressIndicator(
          modifier = Modifier.size(20.dp),
          strokeWidth = 2.dp,
          color = colors.xp,
        )
        Text(
          text = "Replacing local database and rebuilding derived caches...",
          style = typography.bodyMd,
          color = colors.inkSecondary,
        )
      }
    },
    confirmButton = {},
  )
}
